package com.android.dx.mockito.inline.extended.tests;

import android.app.Activity;
import android.app.Application;
import android.app.Instrumentation;
import android.content.pm.ActivityInfo;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.PixelCopy;
import android.view.View;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.test.rule.ActivityTestRule;
import androidx.test.runner.AndroidJUnit4;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class WindowTest {
    @Rule public ActivityTestRule<EmptyActivity> rule =
        new ActivityTestRule<>(EmptyActivity.class, false, false);

    @Test public void fixtureWindow() throws Exception {
        Instrumentation runner = InstrumentationRegistry.getInstrumentation();
        Bundle args = InstrumentationRegistry.getArguments();
        boolean control = "yes".equals(args.getString("control"));
        int night = "yes".equals(args.getString("night"))
            ? Configuration.UI_MODE_NIGHT_YES : Configuration.UI_MODE_NIGHT_NO;
        Application app = (Application) runner.getTargetContext().getApplicationContext();
        CountDownLatch drawn = new CountDownLatch(1);
        AtomicInteger first = new AtomicInteger();
        Application.ActivityLifecycleCallbacks observer = new Application.ActivityLifecycleCallbacks() {
            public void onActivityCreated(Activity a, Bundle state) {
                if (!(a instanceof EmptyActivity)) return;
                View decor = a.getWindow().getDecorView();
                decor.getViewTreeObserver().addOnDrawListener(() -> {
                    if (drawn.getCount() != 0) {
                        Bitmap tile = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888);
                        android.graphics.Canvas canvas = new android.graphics.Canvas(tile);
                        canvas.translate(-decor.getWidth()/2f, -decor.getHeight()/2f);
                        if (decor.getBackground() != null) decor.getBackground().draw(canvas);
                        first.set(tile.getPixel(0, 0));
                        drawn.countDown();
                    }
                });
            }
            public void onActivityStarted(Activity a) {}
            public void onActivityResumed(Activity a) {}
            public void onActivityPaused(Activity a) {}
            public void onActivityStopped(Activity a) {}
            public void onActivitySaveInstanceState(Activity a, Bundle b) {}
            public void onActivityDestroyed(Activity a) {}
        };
        app.registerActivityLifecycleCallbacks(observer);
        try {
            EmptyActivity activity = rule.launchActivity(null);
            assertTrue("no first draw", drawn.await(10, TimeUnit.SECONDS));
            assertEquals(night, activity.getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK);
            ActivityInfo info = activity.getPackageManager().getActivityInfo(activity.getComponentName(), 0);
            assertFalse(info.exported);
            assertEquals("application theme changed", 0, info.applicationInfo.theme);
            if (control) {
                assertEquals(0, info.theme);
                assertNotEquals(0xff212121, first.get());
                return;
            }
            assertNotEquals(0, info.theme);
            assertEquals(0xff212121, first.get());
            Bitmap frame = Bitmap.createBitmap(120, 200, Bitmap.Config.ARGB_8888);
            CountDownLatch copied = new CountDownLatch(1);
            AtomicInteger status = new AtomicInteger(-1);
            runner.runOnMainSync(() -> PixelCopy.request(activity.getWindow(), frame, result -> {
                status.set(result);
                copied.countDown();
            }, new Handler(Looper.getMainLooper())));
            assertTrue("window capture timed out", copied.await(10, TimeUnit.SECONDS));
            assertEquals(PixelCopy.SUCCESS, status.get());
            for (int y = 60; y <= 140; y += 20)
                for (int x = 30; x <= 90; x += 15)
                    assertEquals(0xff212121, frame.getPixel(x, y));
        } finally {
            app.unregisterActivityLifecycleCallbacks(observer);
        }
    }
}
