package com.infinitecommunications.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.util.List;
import java.util.UUID;

import com.infinitecommunications.bridge.data.Models.ChatLine;
import com.infinitecommunications.bridge.data.Models.JoinResult;
import com.infinitecommunications.bridge.data.Models.VoteResult;
import com.infinitecommunications.bridge.data.Models.PlayerRef;
import com.infinitecommunications.bridge.data.Models.Report;
import com.infinitecommunications.bridge.data.Models.Sanction;
import com.infinitecommunications.bridge.data.Models.SanctionType;
import com.infinitecommunications.bridge.data.Repository;
import com.infinitecommunications.bridge.db.Database;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Signalements, chat inter-serveurs et detection de contournement de ban. */
class ReportsAndChatTest {

    private static final String PREFIX = "t_rep_";
    private static Database db;
    private static Repository repo;

    @BeforeAll
    static void setUp() throws Exception {
        assumeTrue(TestDatabase.available(), "Base de test indisponible : test ignore");
        db = TestDatabase.connect(PREFIX);
        repo = new Repository(db);
    }

    @AfterAll
    static void tearDown() throws Exception {
        if (db != null) {
            TestDatabase.dropTables(db, PREFIX);
            db.close();
        }
    }

    @BeforeEach
    void clean() throws Exception {
        db.sync(c -> {
            try (var s = c.createStatement()) {
                s.execute("DELETE FROM " + PREFIX + "announcements");
                s.execute("DELETE FROM " + PREFIX + "reports");
                s.execute("DELETE FROM " + PREFIX + "chat");
                s.execute("DELETE FROM " + PREFIX + "sanctions");
                s.execute("DELETE FROM " + PREFIX + "players");
            }
            return null;
        });
    }

    @Test
    void sanctionsUseBoundedRemoteSignalsOnly() {
        String uuid = UUID.randomUUID().toString();
        repo.publishChat("remote", "", "", "BAN", uuid, "staff_sanction").join();
        long cursor = repo.lastChatId().join();
        repo.publishChat("local", "", "", "MUTE", uuid, "staff_sanction").join();
        repo.publishChat("remote", "User", "", "hello").join();
        repo.publishChat("remote", "", "", "MUTE", uuid, "staff_sanction").join();
        repo.publishChat("remote", "", "", "42", uuid, "staff_warning").join();
        long through = repo.lastChatId().join();
        repo.publishChat("remote", "", "", "BAN", uuid, "staff_sanction").join();
        var signals = repo.sanctionSignals(cursor, through, "local").join();
        assertEquals(2, signals.size());
        assertEquals(uuid, signals.get(0).target());
        assertEquals("MUTE", signals.get(0).reference());
        assertFalse(signals.get(0).warning());
        assertTrue(signals.get(1).warning());
        assertEquals(through, signals.get(1).id());
    }

    @Test
    void lowerSignalIdCommittingAfterNewerChatIsNotSkipped() throws Exception {
        String uuid = UUID.randomUUID().toString();
        long after = repo.lastChatId().join();
        try (var writer = db.rawConnection()) {
            writer.setAutoCommit(false);
            try (var insert = writer.prepareStatement("INSERT INTO " + PREFIX + "chat"
                    + " (server_id,player_name,prefix,message,formatted,created_at,channel)"
                    + " VALUES ('remote','','','MUTE',?,?,'staff_sanction')")) {
                insert.setString(1, uuid);
                insert.setLong(2, System.currentTimeMillis());
                insert.executeUpdate();
            }
            repo.publishChat("other", "User", "", "later chat").join();
            long through = repo.lastChatId().join();
            var pending = repo.sanctionSignals(after, through, "local");
            Thread.sleep(250);
            writer.commit();
            var signals = pending.get(5, java.util.concurrent.TimeUnit.SECONDS);
            assertEquals(1, signals.size());
            assertEquals(uuid, signals.get(0).target());
            assertTrue(signals.get(0).id() < through);
            assertTrue(repo.sanctionSignals(through, through, "local").join().isEmpty());
        }
    }

    @Test
    void longMultilineAnnouncementSurvivesEditingAndManualRelay() {
        String start = "<gradient:#ffeedd:#ff0055>Welcome</gradient>\n";
        String message = start + "x".repeat(4096 - start.length());
        repo.addAnnouncement("draft", 10, "*", false, "Staff").join();
        var row = repo.loadModeration().join().announcements().stream()
                .filter(a -> a.message().equals("draft")).findFirst().orElseThrow();
        repo.editAnnouncement(row.id(), message, 15, "*", false).join();
        assertEquals(message, repo.loadModeration().join().announcements().stream()
                .filter(a -> a.id() == row.id()).findFirst().orElseThrow().message());
        long after = repo.lastChatId().join();
        repo.publishChat("origin", "", "", message, "*", "manual_announcement").join();
        assertEquals(message, repo.fetchChat(after, "remote").join().get(0).message());
    }

    private static Report draft(UUID reporter, String reporterName, UUID target, String targetName, String reason) {
        return new Report(0, reporter, reporterName, target, targetName, reason, "test1",
                System.currentTimeMillis(), 1, "OPEN", null);
    }

    @Test
    @DisplayName("Plusieurs signalements du meme joueur sont regroupes")
    void reportsAreGrouped() {
        UUID target = UUID.randomUUID();
        Report first = repo.addReport(draft(UUID.randomUUID(), "Alice", target, "Tricheur", "vole")).join();
        assertEquals(1, first.count());

        Report second = repo.addReport(draft(UUID.randomUUID(), "Bob", target, "Tricheur", "vole vite")).join();
        assertEquals(first.id(), second.id(), "le signalement doit etre le meme");
        assertEquals(2, second.count());
    }

    @Test
    @DisplayName("Un signalement ne peut etre traite qu'une fois")
    void reportIsHandledOnce() {
        Report report = repo.addReport(draft(UUID.randomUUID(), "Alice", UUID.randomUUID(), "Gene", "insultes")).join();

        assertTrue(repo.closeReport(report.id(), "MUTED", "Modo1").join());
        // Deux moderateurs cliquent en meme temps : le second doit etre informe, pas sanctionner deux fois.
        assertFalse(repo.closeReport(report.id(), "BANNED", "Modo2").join());
        assertEquals("MUTED", repo.findReport(report.id()).join().orElseThrow().status());
    }

    @Test
    @DisplayName("Une fois traite, un nouveau signalement ouvre une entree neuve")
    void handledReportDoesNotAbsorbNewOnes() {
        UUID target = UUID.randomUUID();
        Report first = repo.addReport(draft(UUID.randomUUID(), "Alice", target, "Gene", "spam")).join();
        repo.closeReport(first.id(), "IGNORED", "Modo1").join();

        Report second = repo.addReport(draft(UUID.randomUUID(), "Bob", target, "Gene", "recidive")).join();
        assertFalse(first.id() == second.id());
        assertEquals(1, second.count());
    }

    @Test
    @DisplayName("Le chat ne remonte que les messages des autres serveurs")
    void chatExcludesOwnServer() {
        repo.publishChat("test1", "Dev", "[Modo]", "salut depuis test1").join();
        repo.publishChat("test2", "Autre", "", "salut depuis test2").join();

        List<ChatLine> forTest1 = repo.fetchChat(0, "test1").join();
        assertEquals(1, forTest1.size());
        assertEquals("test2", forTest1.get(0).serverId());
        assertEquals("salut depuis test2", forTest1.get(0).message());

        // Une fois lus, les messages ne sont pas rejoues.
        assertTrue(repo.fetchChat(forTest1.get(0).id(), "test1").join().isEmpty());
    }

    @Test
    @DisplayName("Chaque ligne relayee garde son canal (global, staff, canal thematique)")
    void chatKeepsChannel() {
        long before = repo.lastChatId().join();
        repo.publishChat("test3", "Dev", "", "public").join();
        repo.publishChat("test3", "Modo", "", "entre nous", "{\"text\":\"x\"}", "staff").join();
        repo.publishChat("test3", "Dev", "", "je vends", "{\"text\":\"y\"}", "#commerce").join();

        List<ChatLine> lines = repo.fetchChat(before, "test1").join();
        assertEquals(List.of("global", "staff", "#commerce"), lines.stream().map(ChatLine::channel).toList());
    }

    @Test
    @DisplayName("L'historique des canaux survit a la purge du relais, dans l'ordre et limite")
    void channelHistoryIsKept() {
        for (int i = 1; i <= 5; i++) {
            repo.publishChat("test3", "Dev", "", "offre " + i, "{\"text\":\"offre " + i + "\"}", "#vente").join();
        }
        repo.publishChat("test3", "Dev", "", "public", "{\"text\":\"x\"}", "global").join();

        // Purge du relais (tout ce qui est plus vieux que "dans une seconde"), canaux gardes 2 heures.
        long now = System.currentTimeMillis();
        repo.purgeChat(now + 1000, now - 2L * 3600 * 1000).join();

        List<ChatLine> history = repo.channelHistory("#vente", 3).join();
        assertEquals(List.of("offre 3", "offre 4", "offre 5"), history.stream().map(ChatLine::message).toList(),
                "les 3 plus recents, du plus ancien au plus recent");
        assertTrue(repo.fetchChat(0, "test1").join().stream().noneMatch(l -> "global".equals(l.channel())),
                "le chat global, lui, est purge");

        repo.purgeChat(now + 1000, now + 1000).join();
        assertTrue(repo.channelHistory("#vente", 3).join().isEmpty(), "passe le delai, l'historique part aussi");
    }

    @Test
    @DisplayName("Sondage : vote, changement d'avis, choix invalide, cloture unique")
    void poll() {
        long now = System.currentTimeMillis();
        long id = repo.createPoll("Event ce soir ?", List.of("Oui", "Non"), "Modo", "test1", now + 60_000).join();
        UUID a = UUID.randomUUID();
        UUID b = UUID.randomUUID();
        assertEquals(VoteResult.OK, repo.vote(id, a, 0).join());
        assertEquals(VoteResult.OK, repo.vote(id, b, 0).join());
        assertEquals(VoteResult.OK, repo.vote(id, b, 1).join(), "on peut changer d'avis");
        assertEquals(VoteResult.BAD_CHOICE, repo.vote(id, a, 5).join());
        assertEquals(VoteResult.UNKNOWN, repo.vote(id + 999, a, 0).join());
        assertEquals(List.of(1, 1), java.util.Arrays.stream(repo.pollResults(id, 2).join()).boxed().toList());
        assertEquals(List.of("Oui", "Non"), repo.loadPoll(id).join().options());

        assertTrue(repo.duePolls("test1", now).join().isEmpty(), "pas encore a son terme");
        assertEquals(1, repo.duePolls("test1", now + 120_000).join().size());
        assertTrue(repo.closePoll(id).join());
        assertFalse(repo.closePoll(id).join(), "cloture une seule fois");
        assertEquals(VoteResult.CLOSED, repo.vote(id, a, 1).join());
    }

    @Test
    @DisplayName("Partage d'inventaire : enregistre, relu, puis purge")
    void shareStorage() {
        repo.saveShare("abcdefgh2345", "Dev", "inv", "{items:[]}").join();
        assertEquals("Dev", repo.loadShare("abcdefgh2345").join().owner());
        repo.purgeShares(System.currentTimeMillis() + 1000).join();
        assertEquals(null, repo.loadShare("abcdefgh2345").join());
    }

    @Test
    @DisplayName("Panel staff : regles du chat, annonces et mots filtres")
    void moderationStorage() {
        repo.setChatRule("*", 5, false, "Dev").join();
        repo.setChatRule("test1", 0, true, "Dev").join();
        repo.addAnnouncement("&6Votez pour le serveur !", 30, "*", true, "Dev").join();
        repo.setChatFilter("mot*", true, "Dev").join();
        repo.setChatFilter("mot*", false, "Dev").join();
        var data = repo.loadModeration().join();
        assertEquals(2, data.rules().size());
        assertEquals(1, data.announcements().size());
        assertTrue(data.announcements().get(0).targets("test2"), "\"*\" vise tous les serveurs");
        assertEquals(List.of(new com.infinitecommunications.bridge.data.Models.ChatFilter("mot*", false)), data.filters(),
                "le second setting remplace le premier");

        // Une regle sans effet est retiree ; annonce desactivee puis supprimee ; filtre retire.
        repo.setChatRule("test1", 0, false, "Dev").join();
        long id = data.announcements().get(0).id();
        repo.setAnnouncementEnabled(id, false).join();
        assertFalse(repo.loadModeration().join().announcements().get(0).enabled());
        repo.deleteAnnouncement(id).join();
        repo.deleteChatFilter("mot*").join();
        var after = repo.loadModeration().join();
        assertEquals(1, after.rules().size());
        assertTrue(after.announcements().isEmpty() && after.filters().isEmpty());
    }


    @Test
    @DisplayName("/ignore : ajout, liste par joueur, retrait")
    void ignores() {
        UUID me = UUID.randomUUID();
        var troll = new com.infinitecommunications.bridge.data.Models.PlayerRef(UUID.randomUUID(), "Troll");
        repo.addIgnore(me, troll).join();
        repo.addIgnore(me, troll).join();
        assertEquals(List.of(troll), repo.loadIgnores(me).join(), "pas de doublon");
        assertTrue(repo.loadIgnores(UUID.randomUUID()).join().isEmpty(), "liste propre a chaque joueur");
        repo.removeIgnore(me, troll.uuid()).join();
        assertTrue(repo.loadIgnores(me).join().isEmpty());
    }

    @Test
    @DisplayName("Messages hors ligne : depot, boite limitee, remise unique et purge")
    void offlineMail() {
        UUID absent = UUID.randomUUID();
        assertTrue(repo.addMail(absent, "Dev", "Test1", "coucou", 2).join());
        assertTrue(repo.addMail(absent, "Dev2", "Aurora", "Test2", "tu es la ?", 2).join());
        assertFalse(repo.addMail(absent, "Dev", "Test1", "encore", 2).join(), "boite pleine a 2 messages");

        var mails = repo.takeMail(absent).join();
        assertEquals(List.of("coucou", "tu es la ?"), mails.stream().map(m -> m.message()).toList());
        assertEquals("Dev2", mails.get(1).fromName());
        assertEquals("Aurora", mails.get(1).fromDisplay());
        assertEquals("Dev", mails.get(0).fromDisplay());
        assertTrue(repo.takeMail(absent).join().isEmpty(), "remis une seule fois");

        repo.addMail(absent, "Dev", "Test1", "vieux", 5).join();
        repo.purgeMail(System.currentTimeMillis() + 1000).join();
        assertTrue(repo.takeMail(absent).join().isEmpty(), "purge des messages trop anciens");
    }

    @Test
    @DisplayName("Canal prive : on n'y entre que par un ajout du staff")
    void privateChannel() {
        UUID joueur = UUID.randomUUID();
        UUID invite = UUID.randomUUID();
        repo.upsertPlayer(invite, "Invite", "test1").join();
        assertTrue(repo.createChannel("conseil", "Modo", true).join());

        assertEquals(JoinResult.PRIVATE, repo.joinChannel(joueur, "conseil", false).join(), "adhesion libre refusee");
        assertFalse(repo.joinChannel(joueur, "conseil").join());
        assertEquals(JoinResult.JOINED, repo.joinChannel(invite, "conseil", true).join(), "ajout d'office accepte");
        assertEquals(List.of("Invite"), repo.channelMembers("conseil").join());
        assertTrue(repo.listChannelInfos().join().stream().anyMatch(c -> c.name().equals("conseil") && c.isPrivate()));

        assertTrue(repo.setChannelPrivate("conseil", false).join());
        assertEquals(JoinResult.JOINED, repo.joinChannel(joueur, "conseil", false).join(), "redevenu public");
        assertFalse(repo.setChannelPrivate("inexistant", true).join());
        repo.deleteChannel("conseil").join();
    }

    @Test
    @DisplayName("Canaux thematiques : creation, adhesion, depart et suppression")
    void channelsLifecycle() {
        UUID joueur = UUID.randomUUID();
        assertTrue(repo.createChannel("commerce", "Modo").join());
        assertFalse(repo.createChannel("commerce", "Modo").join(), "un canal n'est cree qu'une fois");
        assertFalse(repo.joinChannel(joueur, "inexistant").join(), "on ne rejoint pas un canal inconnu");

        assertTrue(repo.joinChannel(joueur, "commerce").join());
        assertTrue(repo.joinChannel(joueur, "commerce").join(), "rejoindre deux fois est sans effet");
        assertEquals(List.of("commerce"), repo.memberChannels(joueur).join());
        assertTrue(repo.listChannels().join().contains("commerce"));

        repo.leaveChannel(joueur, "commerce").join();
        assertTrue(repo.memberChannels(joueur).join().isEmpty());

        repo.joinChannel(joueur, "commerce").join();
        assertTrue(repo.deleteChannel("commerce").join());
        assertTrue(repo.memberChannels(joueur).join().isEmpty(), "les membres partent avec le canal");
        assertFalse(repo.deleteChannel("commerce").join());
    }

    @Test
    @DisplayName("La ligne mise en forme (LPC) voyage avec le message")
    void chatCarriesFormattedLine() {
        long before = repo.lastChatId().join();
        String json = "{\"text\":\"[Admin] \",\"color\":\"red\",\"extra\":[\"Dev: salut\"]}";
        repo.publishChat("test3", "Dev", "[Admin]", "salut", json).join();
        repo.publishChat("test3", "Autre", "", "sans mise en forme").join();

        List<ChatLine> lines = repo.fetchChat(before, "test1").join();
        assertEquals(2, lines.size());
        assertEquals(json, lines.get(0).formatted());
        assertEquals(null, lines.get(1).formatted());
    }

    @Test
    @DisplayName("Le chat relaye est purge apres coup")
    void chatIsPurged() {
        repo.publishChat("test2", "Autre", "", "vieux message").join();
        repo.purgeChat(System.currentTimeMillis() + 1000).join();
        assertTrue(repo.fetchChat(0, "test1").join().isEmpty());
    }

    @Test
    @DisplayName("Un compte banni partageant l'adresse est signale, et seulement lui")
    void banEvasionIsDetected() {
        UUID banned = UUID.randomUUID();
        UUID innocent = UUID.randomUUID();
        UUID newcomer = UUID.randomUUID();
        repo.upsertPlayer(banned, "Banni", "test1").join();
        repo.upsertPlayer(innocent, "Colocataire", "test1").join();
        repo.upsertPlayer(newcomer, "Nouveau", "test1").join();
        repo.saveIpHash(banned, "empreinte-A").join();
        repo.saveIpHash(innocent, "empreinte-A").join();
        repo.saveIpHash(newcomer, "empreinte-A").join();
        repo.insertSanction(new Sanction(0, SanctionType.BAN, banned, "Banni", null, "triche", "Modo",
                "minecraft", "test1", System.currentTimeMillis(), null, true)).join();

        List<PlayerRef> matches = repo.bannedSharingIp("empreinte-A", newcomer, System.currentTimeMillis()).join();
        assertEquals(1, matches.size(), "seul le compte banni doit remonter");
        assertEquals("Banni", matches.get(0).name());

        // Une autre adresse ne declenche rien.
        assertTrue(repo.bannedSharingIp("empreinte-B", newcomer, System.currentTimeMillis()).join().isEmpty());
    }

    @Test
    @DisplayName("Les empreintes d'adresse sont oubliees apres le delai")
    void ipHashesArePurged() {
        UUID player = UUID.randomUUID();
        repo.upsertPlayer(player, "Ancien", "test1").join();
        repo.saveIpHash(player, "empreinte-C").join();
        repo.insertSanction(new Sanction(0, SanctionType.BAN, player, "Ancien", null, "triche", "Modo",
                "minecraft", "test1", System.currentTimeMillis(), null, true)).join();

        repo.purgeIpHashes(System.currentTimeMillis() + 1000).join();
        assertTrue(repo.bannedSharingIp("empreinte-C", UUID.randomUUID(), System.currentTimeMillis()).join().isEmpty());
    }

    @Test
    @DisplayName("Le choix de chat global est conserve par joueur")
    void chatModeIsStored() {
        UUID player = UUID.randomUUID();
        repo.upsertPlayer(player, "Dev", "test1").join();
        assertTrue(repo.getChatGlobal(player).join().isEmpty(), "aucun choix au depart");

        repo.setChatGlobal(player, false).join();
        assertEquals(false, repo.getChatGlobal(player).join().orElseThrow());
        repo.setChatGlobal(player, true).join();
        assertEquals(true, repo.getChatGlobal(player).join().orElseThrow());
    }

    @Test
    void historyAndConditionalUnmute() {
        UUID uuid = UUID.randomUUID();
        long now = System.currentTimeMillis();
        Sanction mute = new Sanction(0, SanctionType.MUTE, uuid, "Sample", null, "Report", "Admin",
                "minecraft", "test", now, now + 60000, true);
        long first = repo.insertSanction(mute).join().id();
        repo.insertSanction(new Sanction(0, SanctionType.BAN, UUID.randomUUID(), "Other", null,
                "Reason", "Admin", "discord", "test", now, null, true)).join();
        assertEquals("BAN", repo.punishmentPage(false, 0, 1).join().get(0).kind());
        assertEquals(first, repo.punishmentPage(false, 1, 1).join().get(0).id());
        assertEquals(1, repo.punishmentPage(true, 0, 12).join().size());
        assertEquals(uuid, repo.muteById(first).join().orElseThrow().uuid());
        assertEquals(1, repo.revokeActive(uuid, SanctionType.MUTE, "Staff", now, first).join().size());
        assertTrue(repo.punishmentPage(true, 0, 12).join().isEmpty());
        var row = repo.punishmentPage(false, 1, 1).join().get(0);
        assertEquals("Revoked", row.state());
        assertEquals("Staff", row.endedBy());
        long replacement = repo.insertSanction(mute).join().id();
        assertTrue(repo.revokeActive(uuid, SanctionType.MUTE, "Staff", now, first).join().isEmpty());
        assertEquals(replacement, repo.punishmentPage(true, 0, 1).join().get(0).id());
    }
    @Test
    void staffProfileAndEvidence() {
        UUID target = UUID.randomUUID();
        repo.upsertPlayer(target, "Former", "one").join();
        repo.upsertPlayer(target, "Current", "two").join();
        Report first = repo.addReport(draft(UUID.randomUUID(), "Alice", target, "Current", "Spam"),
                "[one] Current: public example").join();
        repo.addReport(draft(UUID.randomUUID(), "Bob", target, "Current", "Spam again"),
                "[two] Current: repeated").join();
        var profile = repo.profile("Current", true).join().orElseThrow();
        assertEquals(List.of("Former"), profile.aliases());
        assertEquals("two", profile.server());
        assertEquals(1, profile.cases().size());
        assertTrue(repo.profile("Current", false).join().orElseThrow().cases().isEmpty());
        assertTrue(repo.evidence(first.id()).join().contains("[two] Current: repeated"));
        repo.closeReport(first.id(), "CLOSED", "Staff").join();
        assertTrue(repo.evidence(first.id()).join().contains("[one] Current: public example"));
    }

    @Test
    void editPreservesAnnouncementState() {
        repo.addAnnouncement("Original", 10, "*", false, "Admin").join();
        var a = repo.loadModeration().join().announcements().get(0);
        repo.setAnnouncementEnabled(a.id(), false).join();
        repo.editAnnouncement(a.id(), "Updated", 15, "two", true).join();
        var b = repo.loadModeration().join().announcements().get(0);
        assertEquals(a.id(), b.id());
        assertEquals("Updated", b.message());
        assertEquals(15, b.intervalMinutes());
        assertTrue(b.targets("two") && !b.targets("one") && b.discord() && !b.enabled());
    }
}
