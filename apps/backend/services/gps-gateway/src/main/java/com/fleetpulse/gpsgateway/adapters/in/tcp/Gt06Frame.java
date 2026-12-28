package com.fleetpulse.gpsgateway.adapters.in.tcp;

import com.fleetpulse.gpsgateway.domain.device.DeviceStatus;
import com.fleetpulse.gpsgateway.domain.device.Signal;
import java.io.DataInputStream;
import java.io.IOException;
import java.net.ProtocolException;
import java.nio.ByteBuffer;
import java.util.HexFormat;
import java.util.Optional;

/** One GT06 packet of the GS10G tracker. The layout is in docs/specs/FTW-190.md. */
record Gt06Frame(int type, ByteBuffer content, int serial) {
    static final int LOGIN = 0x01;
    static final int LOCATION = 0x12;
    static final int STATUS = 0x13;
    static final int ALARM = 0x16;

    private static final int START = 0x7878;
    private static final int LONG_START = 0x7979;
    private static final int END = 0x0D0A;
    /** Type (1), serial (2) and CRC (2): a packet without content. */
    private static final int MIN_LENGTH = 5;
    private static final int IMEI_BYTES = 8;
    /** In an alarm, the status comes after the location and the cell. */
    private static final int STATUS_AT = 27;
    private static final int ALARM_CODE_AT = STATUS_AT + 3;
    /** Seen when the driver pressed the panic button of the truck (FTW-278). */
    private static final int SOS_CODE = 0x01;
    private static final int ACC_ON = 0b10;
    private static final int POWERED = 0b100;
    /** Percent of each battery level of the protocol, from 0 (empty) to 6 (full). */
    private static final int[] BATTERY_PERCENT = {0, 5, 15, 35, 60, 80, 100};

    /** Reads the next packet. It is empty when the CRC is wrong. */
    static Optional<Gt06Frame> read(DataInputStream in) throws IOException {
        int start = in.readUnsignedShort();
        if (start != START && start != LONG_START) {
            throw new ProtocolException("Not a GT06 packet");
        }
        int length = start == LONG_START ? in.readUnsignedShort() : in.readUnsignedByte();
        if (length < MIN_LENGTH) {
            throw new ProtocolException("GT06 packet too short");
        }
        byte[] body = new byte[length - 2];
        in.readFully(body);
        int crc = in.readUnsignedShort();
        if (in.readUnsignedShort() != END) {
            throw new ProtocolException("GT06 packet without end");
        }
        if (crc != crc(start, length, body)) {
            return Optional.empty();
        }
        ByteBuffer data = ByteBuffer.wrap(body);
        int serialAt = body.length - 2;
        return Optional.of(new Gt06Frame(Byte.toUnsignedInt(body[0]), data.slice(1, serialAt - 1),
                Short.toUnsignedInt(data.getShort(serialAt))));
    }

    /** The tracker waits for an answer only after the login and the status. */
    boolean needsAck() {
        return type == LOGIN || type == STATUS;
    }

    /** The answer to this packet: the same type and serial, without content. */
    byte[] ack() {
        byte[] body = ByteBuffer.allocate(3).put((byte) type).putShort((short) serial).array();
        return ByteBuffer.allocate(10).putShort((short) START).put((byte) MIN_LENGTH).put(body)
                .putShort((short) crc(START, MIN_LENGTH, body)).putShort((short) END).array();
    }

    /** The content of a login is the IMEI: two digits per byte, with a 0 in front. */
    String imei() throws ProtocolException {
        if (content.capacity() != IMEI_BYTES) {
            throw new ProtocolException("GT06 login without IMEI");
        }
        byte[] digits = new byte[IMEI_BYTES];
        content.get(0, digits);
        return HexFormat.of().formatHex(digits).substring(1);
    }

    /** Engine, battery, power and mobile signal. In an alarm they come after the location and the cell. */
    DeviceStatus deviceStatus() throws ProtocolException {
        int at = type == ALARM ? STATUS_AT : 0;
        if (content.capacity() < at + 2) {
            throw new ProtocolException("GT06 packet without status");
        }
        int flags = content.get(at);
        int level = content.get(at + 1);
        // An unknown level is not a reason to close the connection: the positions still arrive.
        Integer battery = level >= 0 && level < BATTERY_PERCENT.length ? BATTERY_PERCENT[level] : null;
        Signal mobile = content.capacity() > at + 2 ? Signal.ofMobile(content.get(at + 2)) : null;
        return new DeviceStatus((flags & ACC_ON) != 0, battery, (flags & POWERED) != 0, mobile, null);
    }

    boolean isPanicButton() {
        return type == ALARM && content.capacity() > ALARM_CODE_AT && content.get(ALARM_CODE_AT) == SOS_CODE;
    }

    /** Flags and code of an alarm for the log: the GS10G has no published list of codes (FTW-278). */
    String alarmCode() {
        return content.capacity() <= ALARM_CODE_AT ? "without code"
                : "0x%02X, flags 0x%02X".formatted(content.get(ALARM_CODE_AT), content.get(STATUS_AT));
    }

    /** CRC-16/X-25 of the length and the body. The length has 2 bytes in a long packet. */
    private static int crc(int start, int length, byte[] body) {
        int crc = start == LONG_START ? crcOf(0xFFFF, length >> 8) : 0xFFFF;
        crc = crcOf(crc, length);
        for (byte value : body) {
            crc = crcOf(crc, value);
        }
        return crc ^ 0xFFFF;
    }

    private static int crcOf(int crc, int value) {
        int result = crc ^ (value & 0xFF);
        for (int bit = 0; bit < 8; bit++) {
            result = (result & 1) == 1 ? (result >> 1) ^ 0x8408 : result >> 1;
        }
        return result;
    }
}
