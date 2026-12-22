// SPDX-License-Identifier: GPL-3.0-only
package igs.skillwork;

/** Per-native-chunk generation witness. A deserialized or unloaded chunk cannot earn timber XP. */
public interface TimberChunk {
    void skillwork$markNewNoise();
    void skillwork$close();
    boolean skillwork$clean(long pos);
}
