#!/usr/bin/env python3
# SPDX-License-Identifier: Apache-2.0
"""Offline content checks only. This does not launch Minecraft or certify a deployment."""
import argparse
import json
import struct
import tomllib
from pathlib import Path
from fabric_build import COMMON,DESERT,NEW,PKG,entries,pin,require

def check(label,condition):
    require(condition,label)
    print('PASS '+label)

def main():
    ap=argparse.ArgumentParser(description=__doc__)
    ap.add_argument('target',choices=['fabric121','neoforge121','forge119','forge120'])
    ap.add_argument('jar',type=Path)
    ap.add_argument('mariadb',type=Path)
    ap.add_argument('json_java',type=Path)
    a=ap.parse_args()
    pin(a.mariadb,'42604178b9e57ec08ee0035079961516f086e455d0141f0b22c6eff29fb2fff4')
    pin(a.json_java,'7dd2de1533e766e2b6c07d8194da85145ad313a167a4760050f5c9b6839604fe')
    outer=entries(a.jar.read_bytes()); fab=a.target=='fabric121'; neo=a.target=='neoforge121'
    check('upstream attribution and Apache terms preserved',all(n in outer for n in ['META-INF/trailhome/NOTICE','META-INF/trailhome/LICENSE']) and b'William278' in outer['META-INF/trailhome/NOTICE'] and b'Apache License' in outer['META-INF/trailhome/LICENSE'])
    if fab:
        meta=json.loads(outer['fabric.mod.json']);common=entries(outer[COMMON]);json_host=entries(outer[DESERT]);driver=NEW
        check('compatible server-side Fabric identity',meta['id']=='huskhomes' and meta['name']=='Trailhome' and meta['environment']=='server')
        libs=[v['file'] for v in meta['jars']]
        check('all and only declared nested libraries present',len(libs)==len(set(libs)) and set(libs)=={n for n in outer if n.endswith('.jar')})
        actual=entries(outer[driver]); fm=json.loads(actual.pop('fabric.mod.json'))
        check('generated Fabric driver identity matches Maven version',fm['id']=='org_mariadb_jdbc_mariadb-java-client' and fm['version']=='3.5.11')
        check('entire JDBC vendor payload unchanged except Fabric declaration',actual==entries(a.mariadb.read_bytes()))
        platform_class=PKG+'trailhome/FabricDirectSaved.class'
    else:
        descriptor='META-INF/'+('neoforge.mods.toml' if neo else 'mods.toml')
        meta=tomllib.loads(outer[descriptor].decode());common=outer;json_host=outer
        targets={'forge119':'[1.19.2,1.19.3)','forge120':'[1.20.1,1.20.2)','neoforge121':'[1.21.1,1.21.2)'}
        deps=meta['dependencies']['trailhome']
        check('native mod ID and server-side game dependency',meta['mods'][0]['modId']=='trailhome' and any(x['modId']=='minecraft' and x['versionRange']==targets[a.target] and x['side']=='SERVER' for x in deps))
        nested=json.loads(outer['META-INF/jarjar/metadata.json'])['jars']
        require(len(nested)==1,'Incorrect driver count')
        driver=nested[0]['path']
        check('fixed JarJar driver coordinate, range and version',nested[0]['identifier']=={'group':'org.mariadb.jdbc','artifact':'mariadb-java-client'} and nested[0]['version']=={'range':'[3.5.11]','artifactVersion':'3.5.11'})
        check('byte-identical nested JDBC vendor JAR',outer[driver]==a.mariadb.read_bytes() and {driver}=={n for n in outer if n.endswith('.jar')})
        platform_class=PKG+({'neoforge121':'neoforge/TrailhomeNeo','forge119':'forge/TrailhomeForge119','forge120':'forge/TrailhomeForge120'}[a.target])+'.class'
    check('expected Java class level for native entry or helper',struct.unpack('>H',outer[platform_class][6:8])[0]==(65 if neo or fab else 61))
    check('compiled MariaDB-only provider and first-run account guard',
          b'Configure a MariaDB service account and password' in common[PKG+'database/MySqlDatabase.class'] and b'Only single-server play without economy' in common[PKG+'database/DatabaseProvider.class'])
    defaults=common[PKG+'config/Settings$DatabaseSettings$DatabaseCredentials.class']
    check('verify-full default and no insecure reconnect/SSL defaults',b'?sslMode=verify-full' in defaults and b'useSSL=false' not in defaults and b'autoReconnect=true' not in defaults)
    check('all direct commands packaged',all(PKG+'command/'+name+'Command.class' in common for name in ['DelHome','DelWarp','EditHome','EditWarp','HomeList','SetHome','SetWarp','WarpList']))
    check('MariaDB creation DDL and foreign keys packaged',b'InnoDB' in common['database/mariadb_schema.sql'] and b'FOREIGN KEY' in common['database/mariadb_schema.sql'])
    check('exact modern JSON-java namespace and POM',all(json_host.get(n)==v for n,v in entries(a.json_java.read_bytes()).items() if n.startswith(('org/json/','META-INF/maven/org.json/'))) and {n for n in json_host if n.startswith('org/json/')}=={n for n in entries(a.json_java.read_bytes()) if n.startswith('org/json/')})
    # Walk nested libraries too; their filenames alone cannot establish driver isolation.
    def walk(z,where):
        found=[]
        for n,b in z.items():
            if n.endswith('.jar'):found+=walk(entries(b),where+'!'+n)
            if n in {'org/mariadb/jdbc/Driver.class','org/h2/Driver.class','com/mysql/cj/jdbc/Driver.class','org/sqlite/JDBC.class','org/postgresql/Driver.class'}:found.append((where,n))
        return found
    check('sole JDBC driver even in transitive nested libraries',walk(outer,'mod')==[('mod!'+driver,'org/mariadb/jdbc/Driver.class')])
    check('no game or test fixture classes in mod root',not any(n.startswith(('net/minecraft/','fixture/','tests/')) and n.endswith('.class') for n in outer))
    check('no local config, credentials or server world shipped',not any(n.startswith(('world/','config/huskhomes/')) or n.endswith(('.pem','.key','.dat','.jks')) for n in outer))

if __name__=='__main__':main()
