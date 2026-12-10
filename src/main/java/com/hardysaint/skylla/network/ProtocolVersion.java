package com.hardysaint.skylla.network;

/**
 * The one place the network protocol version is written down.
 *
 * <p>Each loader must advertise the same value or a client and server on different loaders cannot talk,
 * and the value has to agree with what the packets actually encode. It used to be duplicated in Forge's
 * {@code SkyllaNetwork} and Fabric's transport, which is exactly the kind of pair that drifts silently
 * when one is bumped and the other is not.</p>
 */
public final class ProtocolVersion {
    /** Bumped whenever a packet's wire layout changes. Must match the network round-trip tests. */
    public static final String CURRENT = "9";

    private ProtocolVersion() {
    }
}
