package io.javajam.samples.counter;

import io.javajam.sdk.testkit.LocalJam;
import io.javajam.sdk.testkit.Outcome;
import io.javajam.sdk.util.Bytes;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class CounterTest {

    @Test
    public void countsBytesTest() {
        LocalJam jam = LocalJam.with(new Counter());

        jam.submit(Bytes.utf8("hello"));
        jam.submit(Bytes.utf8("world!!"));

        assertEquals(12, jam.storage().getLong("total"));
    }

    @Test
    public void compiledCountsBytesTest() throws Exception {
        LocalJam jam = LocalJam.compiled(Counter.class);

        Outcome outcome = jam.submit(Bytes.utf8("hello"));

        assertTrue(outcome.refineGas() > 0);
        assertEquals(5, jam.storage().getLong("total"));
    }
}
