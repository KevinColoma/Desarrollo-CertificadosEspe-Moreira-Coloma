#!/usr/bin/env python3
"""Check Build 1 artifacts using only the Python standard library and local files."""

import json
import re
import struct
import unittest
import zlib
from collections import Counter

from compare_public import STAGE_MARKER, compare
from render_install import (
    BUSINESS_GRANTS,
    FOREIGN_KEY,
    IDENTITY_OWNER,
    INDEX,
    OBJECT_GRANTS,
    OWNER,
    READ_TABLES,
    REFERENCE,
    REG,
    RO,
    STAGES,
    TABLE,
    render,
    schema_assertions,
    v2_statements,
)


# GUID ficticio que no se usa para conectarse.
TEST_GUID = "1234567890ABCDEFFEDCBA0987654321"
CREATE_USERS_STAGE = "create-users-tablespace"
REPAIR_SEQUENCE_STAGE = "repair-owner-sequence"
REPAIR_SEQUENCE_GUID = "61A7589F43EB011FE063020013ACF074"
THESIS_DOCS = REFERENCE.parents[2] / "docs/tesis"


def inventory(*rows, guid=TEST_GUID):
    entries = [f"SIGI4C_PUBLIC|{kind}|{json.dumps(fields)}" for kind, fields in rows]
    return "\n".join([f"SIGI4C_PUBLIC_PDB|1920191437|{guid}", *entries,
                      f"SIGI4C_PUBLIC_COUNT|{len(rows)}", STAGE_MARKER, ""])


class InstallArtifactsTest(unittest.TestCase):
    def test_reference_changes_only_owner_in_sql(self):
        original = REFERENCE.read_text(encoding="utf-8")
        original = "\n".join(line for line in original.splitlines() if not line.lstrip().startswith("--"))
        expected = [sql.strip() for sql in original.split(";") if sql.strip()]
        rendered = re.findall(r"EXECUTE IMMEDIATE q'~(.*?)~';", render("schema", TEST_GUID), re.S)
        self.assertEqual([sql.replace('"SIGI4C_OWNER".', '"TESIS_ESPE".') for sql in rendered], expected)
        self.assertEqual(len(rendered), 41)

    def test_ddl_matches_dbml_tables_and_preserves_dependency_order(self):
        dbml_path = THESIS_DOCS / "modelo_v2.dbml"
        self.assertTrue(dbml_path.is_file(), "Include docs/tesis/modelo_v2.dbml in the review package")
        expected_tables = set(re.findall(r"(?m)^Table (\w+)", dbml_path.read_text(encoding="utf-8").upper(),
                                         flags=re.I))
        created = set()
        indexes = set()
        foreign_keys = 0
        for sql in v2_statements():
            if table := TABLE.match(sql):
                self.assertNotIn(table[1], created)
                created.add(table[1])
            elif index := INDEX.match(sql):
                indexes.add(index[1])
                self.assertIn(index[2], created)
            else:
                fk = FOREIGN_KEY.fullmatch(sql)
                self.assertIn(fk[1], created)
                self.assertIn(fk[4], created)
                foreign_keys += 1
        self.assertEqual(len(expected_tables), 17)
        self.assertEqual(created, expected_tables)
        self.assertEqual(indexes, {"UX_DIR_UNICO_ACTIVO", "IX_CERT_DIRECTOR"})
        self.assertEqual(foreign_keys, 22)
        assertions = schema_assertions()
        self.assertEqual(assertions.count("verify_identity("), 14)
        self.assertEqual(Counter(re.findall(r"verify_constraint\('[^']+', '[^']+', '([PURC])'", assertions)),
                         {"P": 17, "U": 15, "R": 22, "C": 12})

    def test_rejects_unapproved_guid_formats_and_known_other_pdbs(self):
        for wrong_guid in (
            "", "0" * 32, "a" * 31, "a" * 32 + "\n", "x' OR 1=1 --",
            "234D871820650B69E0630F02000A8F6E", "234d72dc9740074be0630f02000a3641",
        ):
            with self.subTest(guid=wrong_guid), self.assertRaises(ValueError):
                render("schema", wrong_guid)

    def test_stages_are_single_guarded_blocks(self):
        for stage, (_, user) in STAGES.items():
            with self.subTest(stage=stage):
                guid = REPAIR_SEQUENCE_GUID if stage == REPAIR_SEQUENCE_STAGE else TEST_GUID
                sql = render(stage, guid.lower(), confirm_users_absent=stage == CREATE_USERS_STAGE)
                self.assertNotRegex(sql, r"\{\{[A-Z0-9_]+\}\}")
                self.assertEqual(re.findall(r"(?m)^DECLARE$|^/$", sql), ["DECLARE", "/"])
                self.assertNotRegex(sql, r"(?im)^\s*(?:@|HOST\b|CONNECT\b|SPOOL\b)")
                self.assertIn("WHENEVER SQLERROR EXIT FAILURE ROLLBACK", sql)
                self.assertIn("WHENEVER OSERROR EXIT FAILURE ROLLBACK", sql)
                self.assertIn("SET DEFINE OFF", sql)
                self.assertIn(f"'SESSION_USER') = '{user}'", sql)
                self.assertIn(f"'CURRENT_SCHEMA') = '{user}'", sql)
                self.assertIn("'DB_UNIQUE_NAME') = 'XE'", sql)
                self.assertIn("'CON_NAME') = 'SIGI4C'", sql)
                self.assertIn("'SERVICE_NAME')) = 'sigi4c'", sql)
                self.assertIn("'PROXY_USER') IS NULL", sql)
                self.assertIn(f"l_dbid = 1920191437 AND l_guid = '{guid}'", sql)
                self.assertIn("\nBEGIN\n  verify_destination;\n", sql)
                self.assertEqual(sql.count(f"SIGI4C_STAGE_OK:{stage}"), 1)
                if stage != "credential-session":
                    self.assertTrue(sql.endswith("EXIT SUCCESS ROLLBACK\n"))
                self.assertNotRegex(sql, r"\b(?:XEPDB1|TESIS_ESPE|TESIS_APP_RO|IDENTIFIED BY|DROP)\b")
                self.assertNotRegex(sql, r"\b(?:WITH GRANT OPTION|WITH ADMIN OPTION|SET CONTAINER)\b")
                self.assertNotRegex(sql, r"(?is)\bGRANT\s+[^;]+?\s+TO\s+PUBLIC\b")
                self.assertNotRegex(sql, r"(?i)\bCREATE\s+(?:VIEW|FUNCTION|TYPE)\s+SYS\.")

    def test_preflight_and_accounts_share_fail_closed_storage_checks(self):
        for stage in ("preflight", "accounts"):
            with self.subTest(stage=stage):
                sql = render(stage, TEST_GUID)
                self.assertIn("tablespace_name = 'USERS' AND contents = 'PERMANENT'", sql)
                self.assertIn("status = 'ONLINE' AND segment_space_management = 'AUTO'", sql)
                self.assertIn("UPPER(value) IN ('ALWAYS', 'FORCE', 'PERMITTED', 'PREFERRED')", sql)
                self.assertIn("require(l_count > 0, 'Local USERS has no datafile')", sql)
                self.assertIn("NVL(online_status, '?') <> 'ONLINE'", sql)
                self.assertIn(r"^/opt/oracle/oradata/XE/SIGI4C/[a-zA-Z0-9][a-zA-Z0-9_.-]*\.dbf$", sql)
                self.assertIn("l_available + l_growth >= 67108864", sql)
                self.assertLess(sql.index("\n  verify_storage;"), sql.index(f"SIGI4C_STAGE_OK:{stage}"))
        self.assertIn("Laboratory accounts already exist", render("preflight", TEST_GUID))
        accounts = render("accounts", TEST_GUID)
        self.assertLess(accounts.index("\n  verify_storage;"), accounts.index("CREATE USER"))
        self.assertNotIn("CREATE TABLESPACE", accounts)
        self.assertNotIn("CREATE TABLESPACE", render("preflight", TEST_GUID))

    def test_users_creation_is_opt_in_bounded_and_protected(self):
        with self.assertRaises(ValueError):
            render(CREATE_USERS_STAGE, TEST_GUID)
        with self.assertRaises(ValueError):
            render("accounts", TEST_GUID, confirm_users_absent=True)
        sql = render(CREATE_USERS_STAGE, TEST_GUID, confirm_users_absent=True)
        ddl = sql.index("CREATE TABLESPACE USERS")
        for prerequisite in ("verify_destination;", "USERS already exists", "already registered as a datafile",
                             "already registered as a tempfile", "verify_securefiles;"):
            self.assertLess(sql.index(prerequisite, sql.index("\nBEGIN\n  verify_destination;")), ddl)
        self.assertIn("DATAFILE '/opt/oracle/oradata/XE/SIGI4C/users01.dbf'", sql)
        self.assertIn("SIZE 32M AUTOEXTEND ON NEXT 8M MAXSIZE 96M", sql)
        self.assertNotRegex(sql[ddl:], r"\b(?:REUSE|UNLIMITED|ALTER SYSTEM)\b")
        self.assertGreater(sql.index("\n  verify_storage;"), ddl)

    def test_identity_view_is_narrow_and_gates_account_creation(self):
        identity = render("identity", TEST_GUID)
        self.assertIn("CREATE USER SIGI4C_IDENTITY NO AUTHENTICATION ACCOUNT LOCK", identity)
        self.assertIn("GRANT SELECT ON SYS.V_$PDBS TO SIGI4C_IDENTITY", identity)
        self.assertIn("CREATE VIEW SIGI4C_IDENTITY.SIGI4C_DESTINATION", identity)
        self.assertIn("PDB_IDENTITY_ROWS AUTHID DEFINER", identity)
        self.assertIn("PDB_IDENTITY_ROW(con_id, name, dbid, RAWTOHEX(guid), open_mode)", identity)
        self.assertIn("AND name = SYS_CONTEXT('USERENV', 'CON_NAME')", identity)
        self.assertIn("FROM TABLE(SIGI4C_IDENTITY.CURRENT_PDB_IDENTITY())", identity)
        self.assertIn("WITH READ ONLY", identity)
        self.assertIn("status = 'VALID' AND sharing = 'NONE'", identity)
        accounts = render("accounts", TEST_GUID)
        self.assertLess(accounts.index("verify_destination;"), accounts.index("CREATE USER"))
        self.assertIn("FROM SIGI4C_IDENTITY.SIGI4C_DESTINATION", accounts)
        for stage in ("accounts", "schema", "verify-ro", "verify-reg"):
            self.assertNotIn("SYS.V_$PDBS", render(stage, TEST_GUID))
        self.assertEqual(accounts.count("NO AUTHENTICATION DEFAULT"), 3)
        self.assertEqual(accounts.count("ACCOUNT LOCK'"), 3)
        self.assertEqual(accounts.count("QUOTA 64M ON USERS"), 1)

    def test_exact_grants_and_no_uncontrolled_reg_write(self):
        self.assertEqual(set(READ_TABLES), {
            "PERSONA", "ROL", "PERSONA_ROL", "PROYECTO_INVESTIGACION", "ACTIVIDAD_CERTIFICABLE",
            "ACTIVIDAD_PROYECTO", "LIBRO", "PUBLICACION", "GRUPO_INVESTIGACION", "RED_INVESTIGACION",
            "PARTICIPACION", "PARTICIPACION_FUNCION",
        })
        expected_ro = set(READ_TABLES) | {"V_RO_SOLICITUD_INTERNA"}
        self.assertEqual({name for user, _, name, privilege in BUSINESS_GRANTS
                          if user == RO and privilege == "READ"}, expected_ro)
        self.assertNotIn("SOLICITUD_CERTIFICADO", expected_ro)
        self.assertNotIn("CERTIFICADO", expected_ro)
        self.assertEqual({(name, privilege) for user, _, name, privilege in BUSINESS_GRANTS if user == REG},
                         {("V_REG_PARTICIPACION", "READ"), ("V_REG_SOLICITUD_PREVIA", "READ"),
                          ("REGISTRAR_INTERNA", "EXECUTE")})
        sql = render("interfaces", TEST_GUID)
        actual = re.findall(r"GRANT (READ|EXECUTE) ON (\w+)\.(\w+) TO (\w+)'", sql)
        self.assertEqual({(user, owner, name, privilege) for privilege, owner, name, user in actual},
                         set(BUSINESS_GRANTS))
        self.assertEqual(sql.count("GRANT "), 16)
        self.assertEqual(set(OBJECT_GRANTS) - set(BUSINESS_GRANTS), {
            (user, IDENTITY_OWNER, "SIGI4C_DESTINATION", "READ") for user in (OWNER, RO, REG)
        } | {(IDENTITY_OWNER, "SYS", "V_$PDBS", "SELECT")})
        self.assertEqual(len(OBJECT_GRANTS), 20)
        self.assertIn("require(l_count = 20, 'Object privileges differ", render("audit", TEST_GUID))

    def test_create_sequence_is_granted_only_to_owner_and_audited(self):
        expected_owner = ["CREATE SESSION", "CREATE TABLE", "CREATE VIEW", "CREATE PROCEDURE", "CREATE SEQUENCE"]
        accounts = render("accounts", TEST_GUID)
        grants = re.findall(r"EXECUTE IMMEDIATE 'GRANT (CREATE [A-Z, ]+) TO (SIGI4C_[A-Z0-9_, ]+)';", accounts)
        self.assertEqual([(privileges.split(", "), grantees) for privileges, grantees in grants],
                         [(expected_owner, OWNER), (["CREATE SESSION"], f"{RO}, {REG}")])
        audit = render("audit", TEST_GUID)
        owner_filter = re.search(r"grantee = 'SIGI4C_OWNER'\s+AND privilege IN \(([^)]+)\)", audit)
        self.assertIsNotNone(owner_filter)
        self.assertEqual(re.findall(r"'([^']+)'", owner_filter[1]), expected_owner)
        self.assertIn("grantee IN ('SIGI4C_RO', 'SIGI4C_REG') AND privilege = 'CREATE SESSION'", audit)
        self.assertEqual(audit.count("require(l_count = 7,"), 2)
        self.assertIn("admin_option = 'NO' AND common = 'NO' AND inherited = 'NO'", audit)

    def test_sequence_repair_checks_destination_empty_owner_and_prevents_replay(self):
        with self.assertRaisesRegex(ValueError, "restricted to the confirmed SIGI4C GUID"):
            render(REPAIR_SEQUENCE_STAGE, TEST_GUID)
        sql = render(REPAIR_SEQUENCE_STAGE, REPAIR_SEQUENCE_GUID)
        self.assertIn("FROM SYS.V_$PDBS", sql)
        before, after = sql.split("EXECUTE IMMEDIATE 'GRANT CREATE SEQUENCE TO SIGI4C_OWNER';")
        main = before.split("\nBEGIN\n  verify_destination;\n", 1)[1]
        for expected in (
            "require(SYS_CONTEXT('USERENV', 'ISDBA') = 'TRUE'",
            "verify_public_access;",
            "username = 'SIGI4C_OWNER' AND common = 'NO'",
            "account_status = 'OPEN' AND authentication_type = 'PASSWORD'",
            "require(l_count = 1, 'Expected the local OWNER in OPEN state",
            "account_status = 'LOCKED' AND authentication_type = 'NONE'",
            "require(l_count = 2, 'Runtime accounts must remain",
            "grantee = 'SIGI4C_OWNER' AND privilege = 'CREATE SEQUENCE';\n"
            "  require(l_count = 0, 'CREATE SEQUENCE already present",
            "require(l_count = 4, 'Unexpected OWNER system privilege count before repair');",
            "privilege IN ('CREATE SESSION', 'CREATE TABLE', 'CREATE VIEW', 'CREATE PROCEDURE');",
            "FROM SYS.DBA_ROLE_PRIVS WHERE grantee = 'SIGI4C_OWNER';\n  require(l_count = 0,",
            "FROM SYS.DBA_OBJECTS WHERE owner = 'SIGI4C_OWNER';\n  require(l_count = 0,",
            "FROM SYS.DBA_TABLES WHERE owner = 'SIGI4C_OWNER';\n  require(l_count = 0,",
            "FROM SYS.DBA_SEQUENCES WHERE sequence_owner = 'SIGI4C_OWNER';\n  require(l_count = 0,",
            "FROM SYS.DBA_RECYCLEBIN WHERE owner = 'SIGI4C_OWNER';\n  require(l_count = 0,",
        ):
            self.assertIn(expected, main)
        self.assertEqual(sql.count("EXECUTE IMMEDIATE"), 1)
        self.assertNotIn("SIGI4C_STAGE_OK:", before)
        self.assertIn("require(l_count = 5, 'Expected exactly five system privileges after repair');", after)
        self.assertRegex(after, r"privilege = 'CREATE SEQUENCE'\s+"
                                r"AND admin_option = 'NO' AND common = 'NO' AND inherited = 'NO';\s+"
                                r"require\(l_count = 1, '[^']+'\);\s+"
                                r"DBMS_OUTPUT.PUT_LINE\('SIGI4C_STAGE_OK:repair-owner-sequence'\);")

    def test_public_inventory_and_audit_use_nested_role_closure(self):
        catalog = render("public-inventory", TEST_GUID)
        audit = render("audit", TEST_GUID)
        for sql in (catalog, audit):
            self.assertIn("START WITH grantee = 'PUBLIC'", sql)
            self.assertIn("CONNECT BY NOCYCLE PRIOR granted_role = grantee", sql)
            self.assertIn("SYS.DBA_COL_PRIVS g JOIN public_principals", sql)
        self.assertNotRegex(catalog, r"\b(?:EXECUTE IMMEDIATE|INSERT|DELETE|UPDATE|COMMIT)\b")
        self.assertIn("SIGI4C_PUBLIC_COUNT|", catalog)
        self.assertNotIn("PUBLIC system privileges require separate analysis", audit)
        self.assertIn("Direct role grants are forbidden for laboratory accounts", audit)
        self.assertIn("g.owner IN ('SIGI4C_OWNER', 'SIGI4C_IDENTITY')", audit)
        self.assertIn("g.table_name IN ('V_$PDBS', 'V$PDBS')", audit)
        for stage in ("preflight", "accounts", "audit"):
            self.assertIn("\n  verify_public_access;", render(stage, TEST_GUID))

    def test_only_new_users_have_implicit_public_grant_removed(self):
        for stage, users in (("identity", (IDENTITY_OWNER,)), ("accounts", (OWNER, RO, REG))):
            sql = render(stage, TEST_GUID)
            self.assertIn("AND privilege = 'INHERIT PRIVILEGES' AND common = 'NO' AND inherited = 'NO'", sql)
            self.assertIn("REVOKE INHERIT PRIVILEGES ON USER ' || p_new_user || ' FROM PUBLIC", sql)
            for user in users:
                self.assertRegex(sql, rf"CREATE USER {user} [^;]+;\n  revoke_default_inherit\('{user}'\);")

    def test_public_comparison_accepts_preexisting_rows_and_detects_drift(self):
        role = ("ROLE", ["PUBLIC", "COMMON_READER", "NO", "NO", "YES", "YES", "YES"])
        nested = ("ROLE", ["COMMON_READER", "NESTED_READER", "NO", "NO", "YES", "YES", "YES"])
        standard = ("OBJECT", ["PUBLIC", "SYS", "DBMS_OUTPUT", "SYS", "EXECUTE",
                               "NO", "NO", "YES", "YES", "PACKAGE"])
        new = ("SYSTEM", ["NESTED_READER", "SELECT ANY TABLE", "NO", "NO", "NO"])
        before = inventory(role, nested, standard)
        self.assertEqual(compare(before, inventory(standard, nested, role)), (set(), set()))
        added, removed = compare(before, inventory(role, nested, new))
        self.assertEqual(added, {("SYSTEM", *new[1])})
        self.assertEqual(removed, {("OBJECT", *standard[1])})
        for invalid in (before.replace(STAGE_MARKER, ""), before.replace("COUNT|3", "COUNT|4"),
                        before + "ORA-01234: failed", inventory(role, nested, standard, guid="A" * 32)):
            with self.subTest(invalid=invalid), self.assertRaises(ValueError):
                compare(before, invalid)

    def test_registration_contract_and_external_projection(self):
        interfaces = render("interfaces", TEST_GUID)
        procedure = interfaces.split(f"CREATE PROCEDURE {OWNER}.REGISTRAR_INTERNA", 1)[1].split("~'", 1)[0]
        self.assertRegex(procedure, r"^\s*\(\s*p_persona IN NUMBER,\s*p_participacion IN NUMBER\s*\) AUTHID DEFINER")
        for arg in ("p_persona", "p_participacion"):
            self.assertIn(f"{arg} IS NULL OR {arg} NOT BETWEEN 1 AND 9999999999", procedure)
            self.assertIn(f"{arg} <> TRUNC({arg})", procedure)
        self.assertIn("RAISE_APPLICATION_ERROR(-20401", procedure)
        ownership = re.search(
            r"SELECT COUNT\(\*\) INTO l_matches\s+FROM SIGI4C_OWNER\.PARTICIPACION p\s+"
            r"WHERE p\.id_participacion = p_participacion AND p\.id_persona = p_persona;\s+"
            r"IF l_matches <> 1 THEN\s+"
            r"RAISE_APPLICATION_ERROR\(-20402, 'Participation not found for the supplied person'\);\s+END IF;",
            procedure,
        )
        self.assertIsNotNone(ownership)
        self.assertLess(procedure.index("RAISE_APPLICATION_ERROR(-20401"), ownership.start())
        self.assertLess(ownership.end(), procedure.index("INSERT INTO"))
        self.assertIn("CAST(SYSTIMESTAMP AT TIME ZONE 'America/Guayaquil' AS TIMESTAMP(6))", procedure)
        self.assertRegex(procedure, r"SOLICITUD_CERTIFICADO\s+\(ID_PERSONA, ID_PARTICIPACION, FECHA_SOLICITUD, ESTADO\)"
                                    r"\s+VALUES \(p_persona, p_participacion,\s+"
                                    r"CAST\(SYSTIMESTAMP AT TIME ZONE 'America/Guayaquil' AS TIMESTAMP\(6\)\), 'REGISTRADA'\);")
        self.assertNotRegex(procedure, r"\b(?:COMMIT|ROLLBACK|EXCEPTION|RETURNING|EXECUTE IMMEDIATE"
                                       r"|AUTONOMOUS_TRANSACTION|NEXTVAL|ID_CASO|ID_SOLICITUD|OBSERVACION)\b")
        self.assertEqual(interfaces.count("WITH READ ONLY"), 3)
        ro_view = interfaces.split(f"CREATE VIEW {OWNER}.V_RO_SOLICITUD_INTERNA", 1)[1].split("~'", 1)[0]
        self.assertIn("WHERE s.id_caso IS NULL", ro_view)
        self.assertNotIn("id_director_firmante", ro_view)
        for column in ("id_solicitud", "estado", "fecha_solicitud"):
            self.assertIn(f"CASE WHEN s.id_caso IS NULL THEN s.{column} END", interfaces)
        self.assertIn("ON c.id_solicitud = s.id_solicitud AND s.id_caso IS NULL", interfaces)

    def test_fixture_structure_and_artificial_png(self):
        sql = render("fixture", TEST_GUID)
        self.assertEqual(len(re.findall(r"(?m)^  COMMIT;$", sql)), 1)
        self.assertIn("verify_fixture;\n  COMMIT;", sql)
        self.assertNotRegex(sql, r"\b(?:CREATE TABLE|CREATE USER|ALTER TABLE|GRANT|NEXTVAL|DELETE|TRUNCATE)\b")
        self.assertEqual(len(re.findall(r" := add_participation\(", sql)), 9)
        self.assertEqual(sql.count("@example.invalid"), 3)
        identities = {
            "PERSONA": "ID_PERSONA", "ROL": "ID_ROL", "PROYECTO_INVESTIGACION": "ID_PROYECTO",
            "ACTIVIDAD_CERTIFICABLE": "ID_ACTIVIDAD", "LIBRO": "ID_LIBRO", "PARTICIPACION": "ID_PARTICIPACION",
            "CASO_ADMINISTRATIVO": "ID_CASO", "SOLICITUD_CERTIFICADO": "ID_SOLICITUD",
            "DIRECTOR_FIRMANTE": "ID_DIRECTOR_FIRMANTE", "CERTIFICADO": "ID_CERTIFICADO",
        }
        for table, columns in re.findall(r"INSERT INTO SIGI4C_OWNER\.(\w+)\s*\(([^)]+)\)", sql):
            self.assertNotIn(identities.get(table), [column.strip() for column in columns.split(",")])
        png_hex = re.search(r"HEXTORAW\(\s*'([0-9A-F]+)'\)", sql)[1]
        png = bytes.fromhex(png_hex)
        self.assertEqual(len(png), 69)
        self.assertEqual(png[:8], b"\x89PNG\r\n\x1a\n")
        chunks = []
        offset = 8
        while offset < len(png):
            length, kind = struct.unpack_from(">I4s", png, offset)
            data = png[offset + 8:offset + 8 + length]
            crc, = struct.unpack_from(">I", png, offset + 8 + length)
            self.assertEqual(zlib.crc32(kind + data), crc)
            if kind == b"IDAT":
                self.assertEqual(zlib.decompress(data), b"\0\0\0\0")
            chunks.append(kind)
            offset += 12 + length
        self.assertEqual(chunks, [b"IHDR", b"IDAT", b"IEND"])

    def test_fixture_locks_and_checks_every_v2_table_before_first_insert(self):
        sql = render("fixture", TEST_GUID)
        main = sql.split("\nBEGIN\n  verify_destination;\n", 1)[1]
        expected = [f"{OWNER}.{match[1]}" for stmt in v2_statements() if (match := TABLE.match(stmt))]
        checks = main[:main.index("INSERT INTO")]
        self.assertIn("SELECT COUNT(*) INTO l_count FROM USER_TABLES;", checks)
        self.assertIn("require(l_count = 17, 'Fixture refused: unexpected number of V2 tables');", checks)
        locked, emptiness = checks.split("IN EXCLUSIVE MODE NOWAIT", 1)
        self.assertEqual(re.findall(r"SIGI4C_OWNER\.\w+", locked), expected)
        actual = re.findall(
            r"SELECT COUNT\(\*\) INTO l_count FROM (SIGI4C_OWNER\.\w+) WHERE ROWNUM = 1;\n"
            r"  require\(l_count = 0, 'Fixture refused: \1 already contains rows'\);",
            emptiness,
        )
        self.assertEqual(actual, expected)

    def test_documented_preflights_exit_nonzero_on_failure(self):
        guide = (THESIS_DOCS / "instalacion_esquema_4c.md").read_text(encoding="utf-8")
        self.assertEqual(re.findall(
            r"(?m)^if ! run_stage preflight (preflight-initial|preflight-after-storage); then\n"
            r"  printf[^\n]+\n  exit 1\nfi$",
            guide,
        ), ["preflight-initial", "preflight-after-storage"])
        self.assertIn("  if [[ $stage == preflight ]]; then preflight_ok=1; fi", guide)
        self.assertIn("$stage != create-users-tablespace && $preflight_ok != 1", guide)


if __name__ == "__main__":
    unittest.main(verbosity=2)
