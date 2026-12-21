// SPDX-License-Identifier: Apache-2.0
package net.william278.huskhomes.neoforge;
import net.william278.huskhomes.api.BaseHuskHomesAPI;
public final class NeoTrailhomeAPI extends BaseHuskHomesAPI {
    private NeoTrailhomeAPI(TrailhomeNeo host) { super(host); }
    static void initialize(TrailhomeNeo host) { instance=new NeoTrailhomeAPI(host); }
}
