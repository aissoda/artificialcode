"""Keep the project skill catalog aligned with the registered Herdr roles."""
import json
from pathlib import Path
import re
import unittest

ROOT = Path(__file__).resolve().parents[1]
OC = ROOT / ".opencode"
ROLES = json.loads((ROOT / ".herdr/workspace.json").read_text())
AGENTS = json.loads((OC / "opencode.jsonc").read_text())["agents"]


class RoleSkills(unittest.TestCase):
    def skills(self, role):
        rules = AGENTS[ROLES[role]["agent"]]["permissions"]
        self.assertEqual(rules[0], dict(action="*", resource="*", effect="deny"))
        ids = []
        for rule in rules[1:]:
            self.assertNotEqual(rule["action"], "*")
            if rule["action"] == "skill":
                self.assertEqual(rule["effect"], "allow")
                self.assertRegex(rule["resource"], r"^[a-z0-9:-]+$")
                ids.append(rule["resource"])
        self.assertEqual(len(ids), len(set(ids)))
        return set(ids)

    def test_role_specialties_and_boundaries(self):
        examples = {"Architect": "brainstorming", "Developer": "animate-expo",
                    "Researcher": "ui-research", "QA": "break-ui",
                    "Reviewer": "impeccable", "Debugger": "systematic-debugging"}
        self.assertEqual(ROLES["Architect"]["agent"], "lead")
        self.assertEqual(set(ROLES), set(examples))
        for role, example in examples.items():
            with self.subTest(role=role):
                self.assertIn(example, self.skills(role))
                agent = ROLES[role]["agent"]
                self.assertIn("skill", (OC / "agents" / (agent + ".md")).read_text().lower())
        for agent in ("architect", "expert"):
            self.assertFalse(any(r["action"] == "skill" for r in AGENTS[agent]["permissions"]))
        self.assertEqual({r["action"] for r in AGENTS["researcher"]["permissions"]
                          if r["effect"] != "deny"}, {"skill", "webfetch", "websearch"})
        self.assertNotIn("graphify", self.skills("Researcher"))
        self.assertNotIn("stitch-upload-to-stitch", self.skills("QA"))

    def test_catalog_precedes_first_use_and_diagnostic_actions(self):
        for agent, start in (("lead", "On first use"), ("debugger", "Inspect `python3")):
            with self.subTest(agent=agent):
                prompt = (OC / "agents" / (agent + ".md")).read_text()
                before, marker, _ = prompt.partition(start)
                self.assertTrue(marker)
                self.assertIn("For /hskills", before)
                self.assertIn("without tools", before)
                self.assertIn("first non-catalog", before)

    def test_lookup_matches_role_permissions(self):
        path = OC / "commands/hskills.md"
        self.assertTrue(path.exists(), "Missing /hskills")
        command = path.read_text()
        self.assertIn("$ARGUMENTS", command)
        self.assertNotIn("!`", command)
        self.assertNotIn("@", command)
        listed = {}
        explicit = set()
        for role, line in re.findall(r"^([A-Za-z]+): (.+)$", command, re.M):
            if role in ROLES:
                self.assertNotIn(role, listed)
                listed[role] = {s.rstrip("*") for s in line.split()}
                explicit.update(s[:-1] for s in line.split() if s.endswith("*"))
        self.assertEqual(set(listed), set(ROLES))
        for role in ROLES:
            self.assertEqual(listed[role], self.skills(role), role)
        self.assertEqual(explicit, {"ask-emil", "learn-taste", "pick-ui-library", "prototype"})
        self.assertEqual(len(set.union(*listed.values())), 75)
        self.assertIn("browser", listed["QA"])
        self.assertIn("runtime", command.lower())
