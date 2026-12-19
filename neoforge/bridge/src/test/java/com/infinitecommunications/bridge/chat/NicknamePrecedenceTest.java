package com.infinitecommunications.bridge.chat;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class NicknamePrecedenceTest {
    @Test
    void ftbNicknameWinsOverPreviouslySavedBridgeNickname() {
        assertEquals("SilverComet", Nicknames.chooseDisplayName("Player", "SilverComet", "OldBridgeNick", true));
    }

    @Test
    void clearingFtbNicknameDoesNotReviveBridgeNickname() {
        assertEquals("Player", Nicknames.chooseDisplayName("Player", "Player", "OldBridgeNick", true));
    }

    @Test
    void bridgeNicknameStillWorksWithoutFtbEssentials() {
        assertEquals("BridgeNick", Nicknames.chooseDisplayName("Player", "Player", "BridgeNick", false));
        assertEquals("Player", Nicknames.chooseDisplayName("Player", "", "", false));
    }
}
