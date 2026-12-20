package io.javajam.samples.bootstrap;

import io.javajam.protocol.codec.CodecReader;
import io.javajam.protocol.codec.CodecWriter;
import io.javajam.protocol.entity.pvm.constants.HostCallResult;
import io.javajam.sdk.Service;
import io.javajam.sdk.context.AccumulateContext;
import io.javajam.sdk.context.RefineContext;
import io.javajam.sdk.entity.AccumulateItem;
import io.javajam.sdk.entity.Result;
import io.javajam.sdk.entity.WorkItem;
import io.javajam.sdk.util.Bytes;

import java.io.ByteArrayOutputStream;
import java.util.List;
import java.util.function.Supplier;

// in polkajam's bootstrap service format
public final class Bootstrap implements Service {
    private static final int OK = 0;
    private static final int ERR = 1;
    private static final int RET_SERVICE_ID = 1;
    private static final int RET_TRANSFERRED = 3;
    private static final int RET_HASH = 4;
    private static final int ERROR_CREATE_SERVICE = 0;
    private static final int ERROR_SOLICIT = 1;
    private static final int ERROR_TRANSFER = 3;
    private static final int ERROR_INVALID = 12;

    private static final int RESULTS_KEY = 2;

    @Override
    public Bytes refine(RefineContext ctx, WorkItem item) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        CodecWriter writer = new CodecWriter(out);
        writer.writeUint16(item.index());
        writer.writeByteArray(item.payload().toByteArray());
        return Bytes.wrap(out.toByteArray());
    }

    @Override
    public void accumulate(AccumulateContext ctx, List<AccumulateItem> items) {
        for(AccumulateItem item : items) {
            if(item instanceof Result r && r.isOk()) {
                runInstructions(ctx, r);
            }
        }
    }

    private void runInstructions(AccumulateContext ctx, Result result) {
        CodecReader reader = new CodecReader(result.output().toByteArray());
        if(reader.dataRemaining() < 2) return;

        int itemIndex = reader.readUint16();

        ByteArrayOutputStream resultBytes = new ByteArrayOutputStream();
        CodecWriter results = new CodecWriter(resultBytes);

        int count = Math.max(Instruction.readCount(reader), 0);
        results.writeCompact(count);

        List<Instruction> instructions = Instruction.decodeAll(reader, count, ctx.chainSpec().getWT());
        for(int i = 0; i < count; i++) {
            if(instructions == null || i >= instructions.size() || !instructions.get(i).isKnown()) {
                error(results, ERROR_INVALID);
            } else {
                run(ctx, instructions.get(i), results);
            }
        }

        ByteArrayOutputStream keyBytes = new ByteArrayOutputStream();
        CodecWriter key = new CodecWriter(keyBytes);
        key.writeByte(RESULTS_KEY);
        key.writeByteArray(result.packageHash().toByteArray());
        key.writeUint16(itemIndex);
        ctx.storage().put(Bytes.wrap(keyBytes.toByteArray()), Bytes.wrap(resultBytes.toByteArray()));
    }

    private void run(AccumulateContext ctx, Instruction instruction, CodecWriter results) {
        if(instruction.getTag() == Instruction.SOLICIT) {
            solicit(ctx, instruction, results);
        } else if(instruction.getTag() == Instruction.CREATE_SERVICE) {
            createService(ctx, instruction, results);
        } else {
            transfer(ctx, instruction, results);
        }
    }

    private void solicit(AccumulateContext ctx, Instruction instruction, CodecWriter results) {
        if(!isOk(() -> ctx.solicit(Bytes.wrap(instruction.getHash()), instruction.getLength()))) {
            error(results, ERROR_SOLICIT);
            return;
        }

        results.writeByte(OK);
        results.writeByte(RET_HASH);
        results.writeByteArray(instruction.getHash());
    }

    private void createService(AccumulateContext ctx, Instruction instruction, CodecWriter results) {
        Long id = newService(ctx, instruction);
        if(id == null) {
            error(results, ERROR_CREATE_SERVICE);
            return;
        }

        Bytes code = lookup(ctx, instruction.getHash());
        if(code != null) {
            isOk(() -> ctx.provide(id, code));
        }

        if(!isOk(() -> ctx.transfer(id, instruction.getAmount(), instruction.getMinMemoGas(), Bytes.wrap(instruction.getMemo())))) {
            error(results, ERROR_TRANSFER);
            return;
        }

        results.writeByte(OK);
        results.writeByte(RET_SERVICE_ID);
        results.writeUint32(id);
    }

    private void transfer(AccumulateContext ctx, Instruction instruction, CodecWriter results) {
        if(!isOk(() -> ctx.transfer(instruction.getDestination(), instruction.getAmount(), instruction.getGas(), Bytes.wrap(instruction.getMemo())))) {
            error(results, ERROR_TRANSFER);
            return;
        }

        results.writeByte(OK);
        results.writeByte(RET_TRANSFERRED);
        results.writeUint32(instruction.getDestination());
        results.writeUint64(instruction.getAmount());
        results.writeByteArray(instruction.getMemo());
    }

    private Long newService(AccumulateContext ctx, Instruction instruction) {
        try {
            return ctx.createService(Bytes.wrap(instruction.getHash()), instruction.getLength(), instruction.getMinItemGas(), instruction.getMinMemoGas(),
                    instruction.getRequestedId(), instruction.getDepositOffset());
        } catch (RuntimeException e) {
            return null;
        }
    }

    private Bytes lookup(AccumulateContext ctx, byte[] codeHash) {
        try {
            return ctx.lookup(Bytes.wrap(codeHash));
        } catch (RuntimeException e) {
            return null;
        }
    }

    private boolean isOk(Supplier<HostCallResult> call) {
        try {
            return call.get() == HostCallResult.OK;
        } catch (RuntimeException e) {
            return false;
        }
    }

    private void error(CodecWriter results, int code) {
        results.writeByte(ERR);
        results.writeByte(code);
    }
}
