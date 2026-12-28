package com.fleetpulse.gpsgateway.adapters.in.tcp;

import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.util.HexFormat;
import java.util.Optional;

/** Packets with the layout of docs/specs/FTW-190.md and an invented IMEI, position and cell. */
final class Gt06Packets {
    static final String IMEI = "350000000000099";
    static final String LOGIN = "78780d0103500000000000990001d6f00d0a";
    static final String UNKNOWN_LOGIN = "78780d010350000000000088000109b90d0a";
    static final String LOGIN_ACK = "787805010001d9dc0d0a";
    static final String ENGINE_ON = "78780a1306060411020004c5de0d0a";
    static final String ENGINE_ON_ACK = "787805130004be5c0d0a";
    /** Made by us: the real tracker was only captured with the engine on. */
    static final String ENGINE_OFF = "78780a1304060411020005e3ec0d0a";
    static final String LOCATION =
            "78781f121a0c0f032300cd0004f637086b2ef524983102e4020001000001000d227f0d0a";
    static final String LOCATION_WITHOUT_FIX =
            "78781f121a0c0f032300cd0004f637086b2ef524883102e4020001000001000d37a70d0a";
    static final String ALARM =
            "787825161a0c0f032300cd0004f637086b2ef52498310802e40200010000014606024c02000eedad0d0a";
    /** The code and the flags that the truck sent when the driver pressed the button (FTW-278). */
    static final String PANIC_BUTTON =
            "787825161a0c0f032300cd0004f637086b2ef52498310802e40200010000016606020102000e13160d0a";
    static final String PANIC_BUTTON_WITHOUT_FIX =
            "787825161a0c0f032300cd0004f637086b2ef52488310802e40200010000016606020102000ee5990d0a";

    private Gt06Packets() {
    }

    static Optional<Gt06Frame> read(String hex) throws IOException {
        return Gt06Frame.read(new DataInputStream(new ByteArrayInputStream(HexFormat.of().parseHex(hex))));
    }
}
