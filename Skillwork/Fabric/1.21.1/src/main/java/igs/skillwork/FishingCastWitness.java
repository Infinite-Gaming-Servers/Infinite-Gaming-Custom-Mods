// SPDX-License-Identifier: GPL-3.0-only
package igs.skillwork;

/** Nonpersistent native cast evidence. Generation/restoration outside accepted rod use cannot mint it. */
public interface FishingCastWitness {
    void skillwork$actualCast(FishingObservation.Cast cast);
    FishingObservation.Cast skillwork$takeCast();
}
