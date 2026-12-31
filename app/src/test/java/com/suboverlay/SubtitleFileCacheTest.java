package com.suboverlay;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.content.ComponentCallbacks2;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

public class SubtitleFileCacheTest {
    @Rule public TemporaryFolder tmp = new TemporaryFolder();

    private File writeSrt(String name, String text) throws IOException {
        File f = new File(tmp.getRoot(), name);
        String content = "1\n00:00:01,000 --> 00:00:02,000\n" + text + "\n\n"
                + "2\n00:00:03,000 --> 00:00:04,000\nSecond\n";
        Files.write(f.toPath(), content.getBytes(StandardCharsets.UTF_8));
        return f;
    }

    private static void waitUntilBlocked(Thread t) throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(3);
        while (System.nanoTime() < deadline) {
            Thread.State st = t.getState();
            if (st == Thread.State.TIMED_WAITING || st == Thread.State.WAITING || st == Thread.State.BLOCKED) {
                return;
            }
            Thread.sleep(5);
        }
    }

    @Test public void memoryHitReusesParsedResultAndSurvivesTouch() throws Exception {
        File f = writeSrt("movie.srt", "Hello");
        AtomicInteger parseCount = new AtomicInteger();
        CaptionService.SubtitleFileCache cache = new CaptionService.SubtitleFileCache(3, file -> {
            parseCount.incrementAndGet();
            return CaptionService.SubtitleFileCache.DEFAULT_PARSER.parse(file);
        });

        CaptionService.SubtitleFileCache.LoadResult first = cache.load(f, () -> false);
        assertNotNull(first);
        assertFalse(first.fromMemory);
        assertEquals(1, parseCount.get());
        assertEquals(2, first.cues.size());
        assertEquals("Hello", first.cues.get(0).text);

        // Second read immediately after first (despite first load calling setLastModified) hits memory.
        CaptionService.SubtitleFileCache.LoadResult second = cache.load(f, () -> false);
        assertNotNull(second);
        assertTrue(second.fromMemory);
        assertEquals(1, parseCount.get());
        assertEquals("Hello", second.cues.get(0).text);

        // Touching the file via cache.touch (as CaptionService.arrange does) keeps memory entry valid.
        cache.touch(f, System.currentTimeMillis() + 5_000L);
        CaptionService.SubtitleFileCache.LoadResult third = cache.load(f, () -> false);
        assertNotNull(third);
        assertTrue(third.fromMemory);
        assertEquals(1, parseCount.get());
    }

    @Test public void rewrittenFileIsReparsedWhenSizeOrMtimeChanges() throws Exception {
        File f = writeSrt("rewrite.srt", "Alpha");
        AtomicInteger parseCount = new AtomicInteger();
        CaptionService.SubtitleFileCache cache = new CaptionService.SubtitleFileCache(3, file -> {
            parseCount.incrementAndGet();
            return CaptionService.SubtitleFileCache.DEFAULT_PARSER.parse(file);
        });

        CaptionService.SubtitleFileCache.LoadResult r1 = cache.load(f, () -> false);
        assertFalse(r1.fromMemory);
        assertEquals("Alpha", r1.cues.get(0).text);
        assertEquals(1, parseCount.get());

        // Different size -> must re-read.
        writeSrt("rewrite.srt", "Beta longer line");
        CaptionService.SubtitleFileCache.LoadResult r2 = cache.load(f, () -> false);
        assertFalse(r2.fromMemory);
        assertEquals("Beta longer line", r2.cues.get(0).text);
        assertEquals(2, parseCount.get());

        // Same exact byte size, different lastModified -> must re-read.
        long prevMtime = f.lastModified();
        writeSrt("rewrite.srt", "Gama longer line");
        assertTrue(f.setLastModified(prevMtime + 5_000L));
        CaptionService.SubtitleFileCache.LoadResult r3 = cache.load(f, () -> false);
        assertFalse(r3.fromMemory);
        assertEquals("Gama longer line", r3.cues.get(0).text);
        assertEquals(3, parseCount.get());

        // Subsequent unchanged load hits memory for the updated content.
        CaptionService.SubtitleFileCache.LoadResult r4 = cache.load(f, () -> false);
        assertTrue(r4.fromMemory);
        assertEquals("Gama longer line", r4.cues.get(0).text);
        assertEquals(3, parseCount.get());
    }

    @Test public void mutatingReturnedListDoesNotPolluteCachedResult() throws Exception {
        File f = writeSrt("immutable.srt", "Original");
        CaptionService.SubtitleFileCache cache = new CaptionService.SubtitleFileCache(3);

        CaptionService.SubtitleFileCache.LoadResult first = cache.load(f, () -> false);
        first.cues.set(0, new Srt.Cue(999, 1000, "Tampered"));
        first.cues.add(new Srt.Cue(5000, 6000, "Extra"));

        CaptionService.SubtitleFileCache.LoadResult second = cache.load(f, () -> false);
        assertTrue(second.fromMemory);
        assertNotSame(first.cues, second.cues);
        assertEquals(2, second.cues.size());
        assertEquals("Original", second.cues.get(0).text);
        assertEquals("Second", second.cues.get(1).text);

        second.cues.clear();
        CaptionService.SubtitleFileCache.LoadResult third = cache.load(f, () -> false);
        assertTrue(third.fromMemory);
        assertEquals(2, third.cues.size());
        assertEquals("Original", third.cues.get(0).text);

        // put() must also copy defensively.
        List<Srt.Cue> external = new ArrayList<>();
        external.add(new Srt.Cue(100, 200, "PutText"));
        File f2 = writeSrt("put.srt", "OnDisk");
        cache.put(f2, external);
        external.clear();
        CaptionService.SubtitleFileCache.LoadResult fromPut = cache.load(f2, () -> false);
        assertTrue(fromPut.fromMemory);
        assertEquals(1, fromPut.cues.size());
        assertEquals("PutText", fromPut.cues.get(0).text);
    }

    @Test public void concurrentRequestsForSameFileParseOnlyOnce() throws Exception {
        File f = writeSrt("concurrent.srt", "Shared");
        AtomicInteger parseCount = new AtomicInteger();
        CountDownLatch enteredParse = new CountDownLatch(1);
        CountDownLatch allowFinish = new CountDownLatch(1);

        CaptionService.SubtitleFileCache cache = new CaptionService.SubtitleFileCache(3, file -> {
            parseCount.incrementAndGet();
            enteredParse.countDown();
            try {
                assertTrue("timed out waiting to finish parse", allowFinish.await(5, TimeUnit.SECONDS));
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IOException("interrupted", e);
            }
            return CaptionService.SubtitleFileCache.DEFAULT_PARSER.parse(file);
        });

        AtomicReference<CaptionService.SubtitleFileCache.LoadResult> res1 = new AtomicReference<>();
        AtomicReference<CaptionService.SubtitleFileCache.LoadResult> res2 = new AtomicReference<>();
        AtomicReference<Throwable> err = new AtomicReference<>();

        Thread t1 = new Thread(() -> {
            try { res1.set(cache.load(f, () -> false)); } catch (Throwable e) { err.set(e); }
        }, "loader-1");
        Thread t2 = new Thread(() -> {
            try { res2.set(cache.load(f, () -> false)); } catch (Throwable e) { err.set(e); }
        }, "loader-2");

        t1.start();
        assertTrue(enteredParse.await(5, TimeUnit.SECONDS));
        t2.start();
        waitUntilBlocked(t2);

        allowFinish.countDown();
        t1.join(5_000);
        t2.join(5_000);

        assertNull("unexpected error: " + err.get(), err.get());
        assertEquals(1, parseCount.get());
        assertNotNull(res1.get());
        assertNotNull(res2.get());
        assertFalse(res1.get().fromMemory);
        assertTrue(res2.get().fromMemory);
        assertNotSame(res1.get().cues, res2.get().cues);
        assertEquals("Shared", res1.get().cues.get(0).text);
        assertEquals("Shared", res2.get().cues.get(0).text);
    }

    @Test public void videoSwitchDoesNotBlockWaiterOrNewFile() throws Exception {
        File oldFile = writeSrt("old.srt", "OldMovie");
        File newFile = writeSrt("new.srt", "NewMovie");
        CountDownLatch enteredOld = new CountDownLatch(1);
        CountDownLatch releaseOld = new CountDownLatch(1);

        CaptionService.SubtitleFileCache cache = new CaptionService.SubtitleFileCache(3, file -> {
            if (file.getName().equals("old.srt")) {
                enteredOld.countDown();
                try {
                    assertTrue(releaseOld.await(5, TimeUnit.SECONDS));
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    throw new IOException("interrupted", e);
                }
            }
            return CaptionService.SubtitleFileCache.DEFAULT_PARSER.parse(file);
        });

        Thread oldLeader = new Thread(() -> {
            try { cache.load(oldFile, () -> false); } catch (Throwable ignored) {}
        }, "old-leader");
        oldLeader.start();
        assertTrue(enteredOld.await(5, TimeUnit.SECONDS));

        AtomicBoolean switched = new AtomicBoolean(false);
        AtomicBoolean waiterCancelled = new AtomicBoolean(false);
        Thread oldWaiter = new Thread(() -> {
            try {
                cache.load(oldFile, switched::get);
            } catch (InterruptedException expected) {
                waiterCancelled.set(true);
            } catch (Throwable ignored) {}
        }, "old-waiter");
        oldWaiter.start();
        waitUntilBlocked(oldWaiter);

        // New video's file loads immediately without being blocked by oldFile's in-flight parse.
        CaptionService.SubtitleFileCache.LoadResult newRes = cache.load(newFile, () -> false);
        assertNotNull(newRes);
        assertEquals("NewMovie", newRes.cues.get(0).text);

        // Switching videos wakes and cancels the waiting thread immediately while oldLeader is still running.
        switched.set(true);
        cache.wakeWaiters();
        oldWaiter.join(2_000);
        assertFalse("waiter should have exited immediately on video switch", oldWaiter.isAlive());
        assertTrue(waiterCancelled.get());

        releaseOld.countDown();
        oldLeader.join(5_000);
    }

    @Test public void lruEvictionAndClearAndTrimMemoryPolicy() throws Exception {
        File f1 = writeSrt("f1.srt", "One");
        File f2 = writeSrt("f2.srt", "Two");
        File f3 = writeSrt("f3.srt", "Three");
        File f4 = writeSrt("f4.srt", "Four");
        AtomicInteger parseCount = new AtomicInteger();
        CaptionService.SubtitleFileCache cache = new CaptionService.SubtitleFileCache(3, file -> {
            parseCount.incrementAndGet();
            return CaptionService.SubtitleFileCache.DEFAULT_PARSER.parse(file);
        });

        cache.load(f1, () -> false);
        cache.load(f2, () -> false);
        cache.load(f3, () -> false);
        assertEquals(3, cache.size());
        assertEquals(3, parseCount.get());

        // Touch f1 so f2 becomes least-recently-used.
        assertTrue(cache.load(f1, () -> false).fromMemory);
        cache.load(f4, () -> false);
        assertEquals(3, cache.size());
        assertEquals(4, parseCount.get());

        assertTrue(cache.load(f1, () -> false).fromMemory);
        assertTrue(cache.load(f3, () -> false).fromMemory);
        assertTrue(cache.load(f4, () -> false).fromMemory);
        assertEquals(4, parseCount.get());

        // f2 was evicted.
        assertFalse(cache.load(f2, () -> false).fromMemory);
        assertEquals(5, parseCount.get());

        // invalidate removes a single file; clear removes everything.
        cache.invalidate(f2);
        assertEquals(2, cache.size());
        cache.clear();
        assertEquals(0, cache.size());
        assertFalse(cache.load(f1, () -> false).fromMemory);

        // Trim-memory policy: keep cache on UI_HIDDEN, release on memory pressure.
        assertFalse(CaptionService.shouldClearCacheOnTrimMemory(ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN));
        assertTrue(CaptionService.shouldClearCacheOnTrimMemory(ComponentCallbacks2.TRIM_MEMORY_RUNNING_MODERATE));
        assertTrue(CaptionService.shouldClearCacheOnTrimMemory(ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW));
        assertTrue(CaptionService.shouldClearCacheOnTrimMemory(ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL));
        assertTrue(CaptionService.shouldClearCacheOnTrimMemory(ComponentCallbacks2.TRIM_MEMORY_BACKGROUND));
        assertTrue(CaptionService.shouldClearCacheOnTrimMemory(ComponentCallbacks2.TRIM_MEMORY_COMPLETE));
    }
}
