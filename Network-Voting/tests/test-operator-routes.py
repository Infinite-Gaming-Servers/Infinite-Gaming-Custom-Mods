#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Disposable local config fixtures only. No service, real account, JDK or network needed."""
import os
import subprocess
import sys
import tempfile
import unittest
from pathlib import Path

KIT = Path(__file__).resolve().parents[1] / "operator/kit.py"
G = "gateway"
B = "bridge"


class RouteCli(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory(prefix="igs-vote-routes-", dir="/tmp")
        self.addCleanup(self.tmp.cleanup)
        self.root = Path(self.tmp.name)
        self.gateway, self.bridge, self.view = [self.root / n for n in (G, B, "bridge.view")]
        for d in (self.gateway, self.bridge):
            d.mkdir(mode=0o700)
            self.write(d / "ca", "non-operative-fixture\n")
        for n in ("store", "trust"):
            self.write(self.bridge / n, "non-operative-fixture\n")
        self.g = {"bind.host":"127.0.0.1", "bind.port":"31990", "reward.key":"vote", "reward.amount":"2",
                  "database.network":"network_a", "provider.fixture":"test_only_never_active_provider"}
        self.b = {"bind.host":"127.0.0.1", "bind.port":"31991", "votes.network":"network_a",
                  "tls.keystore":str(self.bridge/"store"), "tls.truststore":str(self.bridge/"trust")}
        self.database(self.g, "database", self.gateway, "vote_ledger", "ingress")
        self.database(self.b, "votes", self.bridge, "vote_ledger", "claimant")
        self.player(1, "alpha")
        self.realm("alpha")

    @staticmethod
    def write(path, text):
        path.write_text(text, encoding="ascii")
        path.chmod(0o600)

    @staticmethod
    def database(p, key, d, schema, user):
        for suffix, value in (("endpoint", "127.0.0.1:31992/"+schema), ("user", user),
                              ("password", "never_used_fixture_password"), ("ca", str(d/"ca"))):
            p[key+"."+suffix] = value

    def player(self, i, realm):
        self.g[f"player.fixture_{i}"] = f"00000000-0000-4000-8000-{i:012d},{realm}"

    def realm(self, name):
        leaf = self.bridge / ("cert-" + name)
        self.write(leaf, "non-operative-fixture\n")
        self.b["realm."+name+".certificate"] = str(leaf)
        # Use neutral role/SQL IDs so longest legal realm names remain testable.
        seq = str(len([k for k in self.b if k.endswith(".certificate")]))
        self.database(self.b, "realm."+name, self.bridge, "store_"+seq, "owner_"+seq)

    def config(self, d, role, p):
        self.write(d/(role+".properties"), "".join(f"{k}={v}\n" for k,v in p.items()))

    def cli(self, *args):
        return subprocess.run([sys.executable, "-I", str(KIT), *map(str,args)], capture_output=True,
                              encoding="ascii", timeout=5, check=False)

    def export(self):
        self.config(self.bridge, B, self.b)
        out = self.cli("export-routes", "--credentials", self.bridge)
        self.assertEqual((out.returncode, out.stderr), (0, ""))
        self.write(self.view, out.stdout)
        return out.stdout

    def check(self, code=0):
        self.config(self.gateway, G, self.g)
        out = self.cli("check-routes", "--credentials", self.gateway, "--bridge-view", self.view)
        self.assertEqual(out.returncode, code, (out.stdout, out.stderr))
        return out

    def test_01_exact_minimum_output_contains_only_role_independent_fields(self):
        self.assertEqual(self.export(), "IGS-VOTE-BRIDGE-ROUTES 1\nnetwork network_a\nledger vote_ledger\nrealm alpha\n")
        self.assertIn("1 routed realm(s) covered by 1", self.check().stdout)

    def test_02_multiple_players_do_not_duplicate_a_destination_or_leak_identity(self):
        self.player(2, "alpha"); self.player(3, "alpha"); self.export()
        out = self.check()
        self.assertEqual(out.stdout, "Route preflight: 1 routed realm(s) covered by 1 bridge enrollment(s).\n")
        self.assertEqual(out.stderr, "")

    def test_03_preprovisioned_unrouted_realms_are_allowed_and_sorted(self):
        self.realm("zeta"); self.realm("beta")
        self.assertTrue(self.export().endswith("realm alpha\nrealm beta\nrealm zeta\n"))
        self.assertIn("covered by 3", self.check().stdout)

    def test_04_missing_destinations_are_named_once_and_sorted_without_player_details(self):
        self.player(2, "zeta"); self.player(3, "beta"); self.player(4, "zeta"); self.export()
        out = self.check(3)
        self.assertEqual((out.stdout, out.stderr), ("", "Route preflight: routed but not enrolled: beta, zeta\n"))

    def test_05_disjoint_networks_with_identical_realm_names_are_refused(self):
        self.b["votes.network"] = "network_b"; self.export()
        self.assertIn("network identifiers differ", self.check(3).stderr)

    def test_06_gateway_does_not_need_access_to_bridge_credentials(self):
        self.export(); self.bridge.rename(self.root/"disconnected-role")
        self.assertIn("covered by 1", self.check().stdout)

    def test_07_export_does_not_need_a_player_roster_or_gateway_credentials(self):
        self.gateway.rename(self.root/"withheld-role")
        self.assertIn("realm alpha\n", self.export())

    def test_08_new_realm_requires_fresh_export(self):
        self.export(); self.realm("delta"); self.player(2, "delta")
        self.assertIn("delta", self.check(3).stderr)
        self.export(); self.assertIn("2 routed", self.check().stdout)

    def test_09_wrong_view_format_version_is_not_interpreted(self):
        data = self.export().replace("ROUTES 1", "ROUTES 2")
        self.write(self.view, data); self.check(2)

    def test_10_duplicate_enrollments_in_view_are_not_accepted(self):
        data = self.export() + "realm alpha\n"
        self.write(self.view, data); self.check(2)

    def test_11_empty_or_incomplete_view_cannot_pass(self):
        self.export(); self.write(self.view, "IGS-VOTE-BRIDGE-ROUTES 1\nnetwork network_a\n")
        self.check(2)

    def test_12_cross_role_extraneous_fields_do_not_leak_into_output(self):
        data = self.export() + "provider.fixture=never_relay_this\n"
        self.write(self.view, data); out = self.check(2)
        self.assertNotIn("never_relay_this", out.stdout + out.stderr)

    def test_13_view_must_be_owner_private(self):
        self.export(); self.view.chmod(0o644); self.check(2)

    def test_14_export_and_check_at_full_128_realm_limit(self):
        self.b = {k:v for k,v in self.b.items() if not k.startswith("realm.")}
        for i in range(128):
            name = "r"*61 + f"{i:03}"
            self.realm(name); self.player(i+1,name)
        data = self.export()
        self.assertEqual(data.count("\nrealm "), 128)
        self.assertIn("128 routed realm(s) covered by 128", self.check().stdout)

    def test_15_private_config_outside_supported_profile_refused_without_echo(self):
        self.export(); self.g["reward.key"]="UNSUPPORTED"
        out=self.check(2)
        self.assertNotIn("UNSUPPORTED", out.stderr)
        self.assertNotIn("never_used_fixture_password", out.stderr)

    def test_16_equal_network_names_on_differently_named_ledgers_are_rejected(self):
        self.g["database.endpoint"] = "127.0.0.1:31993/different_ledger"
        self.export(); self.assertIn("ledger schema names differ", self.check(3).stderr)

    def test_17_private_host_aliases_can_refer_to_the_same_logical_ledger(self):
        self.g["database.endpoint"] = "10.0.0.4:31993/vote_ledger"
        self.export(); out=self.check()
        self.assertEqual(out.stdout, "Route preflight: 1 routed realm(s) covered by 1 bridge enrollment(s).\n")


if __name__ == "__main__":
    if os.geteuid() == 0:
        sys.exit("Run as a non-root test user in a disposable environment.")
    unittest.main(verbosity=2)
