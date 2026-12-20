package io.javajam.samples.bootstrap;

import io.javajam.protocol.codec.CodecReader;
import io.javajam.protocol.core.constants.CodecConstants;

import java.util.ArrayList;
import java.util.List;

final class Instruction {
    static final int CREATE_SERVICE = 0;
    static final int TRANSFER = 2;
    static final int SOLICIT = 7;

    private static final int SALT_LENGTH = 32;

    private final int tag;
    private byte[] hash;
    private long length;
    private long minItemGas;
    private long minMemoGas;
    private long amount;
    private byte[] memo;
    private long depositOffset;
    private Long requestedId;
    private long destination;
    private long gas;

    private Instruction(int tag) {
        this.tag = tag;
    }

    static List<Instruction> decodeAll(CodecReader reader, int count, int memoLength) {
        List<Instruction> instructions = new ArrayList<>();
        for(int i = 0; i < count; i++) {
            if(!has(reader, 1)) return null;
            Instruction instruction = new Instruction(reader.readUnsignedByte());
            instructions.add(instruction);
            if(!instruction.decode(reader, memoLength)) return null;
            if(!instruction.isKnown()) return instructions;
        }
        return reader.dataRemaining() == SALT_LENGTH ? instructions : null;
    }

    private boolean decode(CodecReader reader, int memoLength) {
        if(tag == SOLICIT) {
            if(!has(reader, CodecConstants.HASH_LENGTH + 8)) return false;
            hash = reader.readByteArray(CodecConstants.HASH_LENGTH);
            length = reader.readUint64().longValue();
        } else if(tag == TRANSFER) {
            if(!has(reader, 4 + 8 + 8 + memoLength)) return false;
            destination = reader.readUint32();
            amount = reader.readUint64().longValue();
            gas = reader.readUint64().longValue();
            memo = reader.readByteArray(memoLength);
        } else if(tag == CREATE_SERVICE) {
            if(!has(reader, CodecConstants.HASH_LENGTH + 8 * 4 + memoLength)) return false;
            hash = reader.readByteArray(CodecConstants.HASH_LENGTH);
            length = reader.readUint64().longValue();
            minItemGas = reader.readUint64().longValue();
            minMemoGas = reader.readUint64().longValue();
            amount = reader.readUint64().longValue();
            memo = reader.readByteArray(memoLength);

            int registration = readOptionTag(reader);
            if(registration < 0) return false;
            if(registration == 1 && !skipName(reader)) return false;

            if(!has(reader, 8)) return false;
            depositOffset = reader.readUint64().longValue();

            int id = readOptionTag(reader);
            if(id < 0) return false;
            if(id == 1) {
                if(!has(reader, 4)) return false;
                requestedId = reader.readUint32();
            }
        }
        return true;
    }

    private static boolean skipName(CodecReader reader) {
        int length = readCount(reader);
        if(length < 0 || !has(reader, length)) return false;
        reader.readByteArray(length);
        return true;
    }

    private static int readOptionTag(CodecReader reader) {
        if(!has(reader, 1)) return -1;
        int tag = reader.readUnsignedByte();
        return tag > 1 ? -1 : tag;
    }

    static int readCount(CodecReader reader) {
        if(!has(reader, 1)) return -1;
        int prefix = reader.getData()[reader.getPosition()] & 0xff;
        if(!has(reader, 1 + Integer.numberOfLeadingZeros(~prefix & 0xff) - 24)) return -1;
        try {
            return reader.readLength(1);
        } catch (RuntimeException e) {
            return -1;
        }
    }

    private static boolean has(CodecReader reader, int length) {
        return reader.dataRemaining() >= length;
    }

    boolean isKnown() {
        return tag == SOLICIT || tag == TRANSFER || tag == CREATE_SERVICE;
    }

    int getTag() {
        return tag;
    }

    byte[] getHash() {
        return hash;
    }

    long getLength() {
        return length;
    }

    long getMinItemGas() {
        return minItemGas;
    }

    long getMinMemoGas() {
        return minMemoGas;
    }

    long getAmount() {
        return amount;
    }

    byte[] getMemo() {
        return memo;
    }

    long getDepositOffset() {
        return depositOffset;
    }

    Long getRequestedId() {
        return requestedId;
    }

    long getDestination() {
        return destination;
    }

    long getGas() {
        return gas;
    }
}
