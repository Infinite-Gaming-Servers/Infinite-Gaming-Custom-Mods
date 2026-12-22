#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Print offline minimal SQL grants for already-created dedicated REQUIRE SSL users; never executes."""
import argparse
import ipaddress
import re

TABLES = {
    "gateway": (("SELECT","vote_scope"),("SELECT","vote_delivery"),("INSERT","vote_delivery"),("REFERENCES","vote_key_hold")),
    "bridge": (("SELECT","vote_scope"),("SELECT","vote_delivery"),("UPDATE (lease_token,lease_until,delivered_at)","vote_delivery"),
               ("SELECT","vote_key_hold"),("INSERT (delivery_id,reason)","vote_key_hold")),
    "realm": (("SELECT","crate_realm"),("SELECT","virtual_key_catalog"),("SELECT","virtual_key_balance"),("SELECT","vote_key_receipt"),
              ("INSERT","virtual_key_balance"),("INSERT","vote_key_receipt"),("UPDATE (quantity)","virtual_key_balance"),
              ("SELECT","vote_missing_key_fence"),("INSERT (delivery_id,player,key_id,quantity)","vote_missing_key_fence")),
    "health": (("SELECT (singleton,network)","vote_scope"),("SELECT (reason)","vote_key_hold")),
}

def plan(role, schema, user, host):
    if role not in TABLES or not re.fullmatch(r"[A-Za-z0-9_]{1,64}",schema) or not re.fullmatch(r"[A-Za-z0-9_]{1,64}",user):
        raise ValueError()
    addr=ipaddress.IPv4Address(host)
    if not (addr.is_loopback or any(addr in ipaddress.IPv4Network(n) for n in ("10.0.0.0/8","172.16.0.0/12","192.168.0.0/16"))):
        raise ValueError()
    who = f"'{user}'@'{addr}'"
    return "\n".join([f"GRANT {permission} ON `{schema}`.`{table}` TO {who};"
                     for permission,table in TABLES[role]]+[
                     f"ALTER USER {who} REQUIRE SSL;",
                     f"SHOW GRANTS FOR {who};"])

if __name__ == "__main__":
    p=argparse.ArgumentParser(description=__doc__)
    p.add_argument("role",choices=TABLES)
    p.add_argument("schema"); p.add_argument("user"); p.add_argument("host")
    a=p.parse_args()
    try:
        print(plan(a.role,a.schema,a.user,a.host))
    except ValueError:
        p.exit(2,"Grant plan refused. Use explicit simple identifiers and an approved private host.\n")
