package io.javajam.samples.bootstrap;

import io.javajam.protocol.codec.CodecWriter;
import io.javajam.protocol.entity.work_report.WorkExecResultEnum;
import io.javajam.sdk.testkit.LocalJam;
import io.javajam.sdk.testkit.Outcome;
import io.javajam.sdk.util.Bytes;
import io.javajam.util.crypto.Blake2b;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;

public class BootstrapTest {
    private static final byte[] CODE = "not really code".getBytes(StandardCharsets.UTF_8);

    @Test
    public void createsServiceTest() {
        LocalJam jam = LocalJam.with(new Bootstrap());
        byte[] codeHash = Blake2b.hash(CODE);

        ByteArrayOutputStream solicitBytes = new ByteArrayOutputStream();
        CodecWriter solicit = instructions(solicitBytes, 1);
        solicit.writeByte(7);
        solicit.writeByteArray(codeHash);
        solicit.writeUint64(CODE.length);
        assertEquals(WorkExecResultEnum.OK, jam.submit(salted(solicitBytes, solicit)).accumulate());

        jam.providePreimage(Bytes.wrap(CODE));

        Outcome outcome = jam.submit(createService(null, 0));

        assertEquals(WorkExecResultEnum.OK, outcome.accumulate());
        assertEquals(1, outcome.transfers().size());
        long id = outcome.transfers().get(0).receiver();
        assertEquals(5000, outcome.transfers().get(0).amount());
        assertEquals(1, jam.getBalance(id).compareTo(BigInteger.ZERO));

        ByteArrayOutputStream expectedBytes = new ByteArrayOutputStream();
        CodecWriter expected = new CodecWriter(expectedBytes);
        expected.writeCompact(1);
        expected.writeByte(0);
        expected.writeByte(1);
        expected.writeUint32(id);
        assertEquals(Bytes.wrap(expectedBytes.toByteArray()), jam.storage().get(resultsKey(outcome)));
    }

    @Test
    public void requestedIdTest() {
        LocalJam jam = LocalJam.with(new Bootstrap()).privileged();

        Outcome outcome = jam.submit(createService(5L, 100));

        assertEquals(WorkExecResultEnum.OK, outcome.accumulate());
        assertEquals(1, outcome.transfers().size());
        assertEquals(5, outcome.transfers().get(0).receiver());
    }

    @Test
    public void storageOffsetNotManagerTest() {
        LocalJam jam = LocalJam.with(new Bootstrap());

        Outcome outcome = jam.submit(createService(null, 100));

        assertEquals(WorkExecResultEnum.OK, outcome.accumulate());
        assertEquals(error(0), jam.storage().get(resultsKey(outcome)));
    }

    @Test
    public void emptyPayloadTest() {
        LocalJam jam = LocalJam.with(new Bootstrap());

        Outcome outcome = jam.submit(Bytes.wrap(new byte[0]));

        assertEquals(WorkExecResultEnum.OK, outcome.accumulate());
        assertEquals(Bytes.wrap(new byte[] { 0 }), jam.storage().get(resultsKey(outcome)));
    }

    @Test
    public void compiledTest() throws Exception {
        LocalJam jam = LocalJam.compiled(Bootstrap.class).privileged();

        Outcome created = jam.submit(createService(5L, 0));
        assertEquals(WorkExecResultEnum.OK, created.accumulate());
        assertEquals(5, created.transfers().get(0).receiver());

        Outcome noInstruction = jam.submit(Bytes.wrap(new byte[] { 1 }));
        assertEquals(WorkExecResultEnum.OK, noInstruction.accumulate());
        assertEquals(Bytes.wrap(new byte[] { 0 }), jam.storage().get(resultsKey(noInstruction)));

        Outcome noHash = jam.submit(Bytes.wrap(new byte[] { 1, 7 }));
        assertEquals(WorkExecResultEnum.OK, noHash.accumulate());
        assertEquals(error(12), jam.storage().get(resultsKey(noHash)));

        byte[] full = createService(null, 0).toByteArray();
        byte[] noOption = new byte[full.length - 33]; // drops the requested id option and the salt
        System.arraycopy(full, 0, noOption, 0, noOption.length);
        Outcome cut = jam.submit(Bytes.wrap(noOption));
        assertEquals(WorkExecResultEnum.OK, cut.accumulate());
        assertEquals(error(12), jam.storage().get(resultsKey(cut)));
    }

    // a payload must end in exactly the salt
    @Test
    public void wrongLengthTest() {
        LocalJam jam = LocalJam.with(new Bootstrap());

        byte[] full = createService(null, 0).toByteArray();
        byte[] longer = new byte[full.length + 1];
        System.arraycopy(full, 0, longer, 0, full.length);
        Outcome outcome = jam.submit(Bytes.wrap(longer));

        assertEquals(WorkExecResultEnum.OK, outcome.accumulate());
        assertEquals(0, outcome.transfers().size());
        assertEquals(error(12), jam.storage().get(resultsKey(outcome)));
    }

    @Test
    public void oversizedNameTest() {
        LocalJam jam = LocalJam.with(new Bootstrap());

        ByteArrayOutputStream createBytes = new ByteArrayOutputStream();
        CodecWriter create = instructions(createBytes, 1);
        create.writeByte(0);
        create.writeByteArray(Blake2b.hash(CODE));
        create.writeUint64(CODE.length);
        create.writeUint64(1000);
        create.writeUint64(1000);
        create.writeUint64(5000);
        create.writeByteArray(new byte[128]);
        create.writeByte(1); // a registration name
        create.writeCompact(1000); // longer than the rest of the payload
        Outcome outcome = jam.submit(salted(createBytes, create));

        assertEquals(WorkExecResultEnum.OK, outcome.accumulate());
        assertEquals(0, outcome.transfers().size());
        assertEquals(error(12), jam.storage().get(resultsKey(outcome)));
    }

    @Test
    public void unknownInstructionTest() {
        LocalJam jam = LocalJam.with(new Bootstrap());

        ByteArrayOutputStream unknownBytes = new ByteArrayOutputStream();
        CodecWriter unknown = instructions(unknownBytes, 1);
        unknown.writeByte(17); // panic, which this bootstrap doesn't do
        Outcome outcome = jam.submit(salted(unknownBytes, unknown));

        assertEquals(WorkExecResultEnum.OK, outcome.accumulate());
        assertEquals(error(12), jam.storage().get(resultsKey(outcome)));
    }

    @Test
    public void truncatedInstructionTest() {
        LocalJam jam = LocalJam.with(new Bootstrap());

        ByteArrayOutputStream truncatedBytes = new ByteArrayOutputStream();
        CodecWriter truncated = instructions(truncatedBytes, 1);
        truncated.writeByte(7);
        truncated.writeByteArray(new byte[10]); // a solicit needs a 32 byte hash and a length
        Outcome outcome = jam.submit(Bytes.wrap(truncatedBytes.toByteArray()));

        assertEquals(WorkExecResultEnum.OK, outcome.accumulate());
        assertEquals(error(12), jam.storage().get(resultsKey(outcome)));
    }

    @Test
    public void rejectedTransferTest() {
        LocalJam jam = LocalJam.with(new Bootstrap());

        ByteArrayOutputStream transferBytes = new ByteArrayOutputStream();
        CodecWriter transfer = instructions(transferBytes, 1);
        transfer.writeByte(2);
        transfer.writeUint32(jam.getServiceId());
        transfer.writeUint64(Long.MIN_VALUE);
        transfer.writeUint64(1000);
        transfer.writeByteArray(new byte[128]);
        Outcome outcome = jam.submit(salted(transferBytes, transfer));

        assertEquals(WorkExecResultEnum.OK, outcome.accumulate());
        assertEquals(error(3), jam.storage().get(resultsKey(outcome)));
    }

    private static Bytes createService(Long id, long storageOffset) {
        ByteArrayOutputStream createBytes = new ByteArrayOutputStream();
        CodecWriter create = instructions(createBytes, 1);
        create.writeByte(0);
        create.writeByteArray(Blake2b.hash(CODE));
        create.writeUint64(CODE.length);
        create.writeUint64(1000); // min item gas
        create.writeUint64(1000); // min memo gas
        create.writeUint64(5000); // endowment
        create.writeByteArray(new byte[128]);
        create.writeByte(0); // no registration
        create.writeUint64(storageOffset);
        if(id == null) {
            create.writeByte(0);
        } else {
            create.writeByte(1);
            create.writeUint32(id);
        }
        return salted(createBytes, create);
    }

    private static Bytes error(int code) {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        CodecWriter writer = new CodecWriter(bytes);
        writer.writeCompact(1);
        writer.writeByte(1);
        writer.writeByte(code);
        return Bytes.wrap(bytes.toByteArray());
    }

    private static Bytes resultsKey(Outcome outcome) {
        ByteArrayOutputStream keyBytes = new ByteArrayOutputStream();
        CodecWriter key = new CodecWriter(keyBytes);
        key.writeByte(2);
        key.writeByteArray(outcome.packageHash().toByteArray());
        key.writeUint16(0);
        return Bytes.wrap(keyBytes.toByteArray());
    }

    private static CodecWriter instructions(ByteArrayOutputStream bytes, int count) {
        CodecWriter writer = new CodecWriter(bytes);
        writer.writeCompact(count);
        return writer;
    }

    private static Bytes salted(ByteArrayOutputStream bytes, CodecWriter writer) {
        writer.writeByteArray(new byte[32]);
        return Bytes.wrap(bytes.toByteArray());
    }
}
