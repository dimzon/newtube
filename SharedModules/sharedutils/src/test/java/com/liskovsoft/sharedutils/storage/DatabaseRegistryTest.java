package com.liskovsoft.sharedutils.storage;

import static org.junit.Assert.assertEquals;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class DatabaseRegistryTest {
    private static class FakeDatabase implements AppDatabase {
        final String name;
        final List<String> events;

        FakeDatabase(String name, List<String> events) {
            this.name = name;
            this.events = events;
        }

        @Override
        public void closeForBackup() {
            events.add("close:" + name);
        }

        @Override
        public void reopenAfterBackup() {
            events.add("reopen:" + name);
        }
    }

    @Before
    public void setUp() {
        DatabaseRegistry.resetForTest();
    }

    @After
    public void tearDown() {
        DatabaseRegistry.resetForTest();
    }

    @Test
    public void closeAndReopenAllRegisteredDatabasesInOrder() {
        List<String> events = new ArrayList<>();
        FakeDatabase a = new FakeDatabase("a", events);
        FakeDatabase b = new FakeDatabase("b", events);

        DatabaseRegistry.register(a);
        DatabaseRegistry.register(b);
        DatabaseRegistry.register(a); // duplicate ignored

        DatabaseRegistry.closeAll();
        DatabaseRegistry.reopenAll();

        assertEquals(Arrays.asList("close:a", "close:b", "reopen:a", "reopen:b"), events);
    }

    @Test
    public void deferredWritesRunInOrderAndFlushWaits() {
        List<String> events = new ArrayList<>();
        DatabaseRegistry.executeDeferredWrite(() -> events.add("one"));
        DatabaseRegistry.executeDeferredWrite(() -> events.add("two"));

        DatabaseRegistry.flushDeferredWrites();

        assertEquals(Arrays.asList("one", "two"), events);
    }

    @Test
    public void unregisterRemovesDatabase() {
        List<String> events = new ArrayList<>();
        FakeDatabase a = new FakeDatabase("a", events);

        DatabaseRegistry.register(a);
        DatabaseRegistry.unregister(a);

        DatabaseRegistry.closeAll();
        DatabaseRegistry.reopenAll();

        assertEquals(0, events.size());
    }
}
