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
                    "Debugger": "systematic-debugging"}
        self.assertEqual(ROLES["Architect"]["agent"], "lead")
        self.assertEqual(set(ROLES), set(examples))
        for role, example in examples.items():
            with self.subTest(role=role):
                self.assertIn(example, self.skills(role))
                agent = ROLES[role]["agent"]
                self.assertIn("skill", (OC / "agents" / (agent + ".md")).read_text().lower())
        for agent in ("architect", "expert"):
            self.assertFalse(any(r["action"] == "skill" for r in AGENTS[agent]["permissions"]))
        for old in ("qa", "reviewer", "researcher"):
            self.assertNotIn(old, AGENTS)
            self.assertFalse((OC / "agents" / (old + ".md")).exists())
        self.assertIn("break-ui", self.skills("Developer"))
        self.assertIn("impeccable", self.skills("Debugger"))
        self.assertNotIn("stitch-upload-to-stitch", self.skills("Debugger"))

    def test_only_four_commands_and_no_shell_interpolation_or_agent_switch(self):
        commands = {p.stem: p.read_text() for p in (OC / "commands").glob("*.md")}
        self.assertEqual(set(commands), {"project", "pstatus", "control", "fix"})
        for value in commands.values():
            self.assertIn("$ARGUMENTS", value)
            self.assertNotIn("!`", value)
            self.assertNotRegex(value, r"(?m)^(?:agent|model|subtask):")
        for token in ("blueprint", "preview", "approval"):
            self.assertIn(token, commands["project"].lower())
        for token in ("pause", "resume", "close"):
            self.assertIn(token, commands["control"])
        self.assertIn("Debugger", commands["fix"])
        self.assertIn("read-only", commands["fix"])
        self.assertIn("skills", commands["pstatus"])

    def test_approval_is_separate_from_preview_and_workers_have_no_direct_grants(self):
        for role in ROLES:
            rules = AGENTS[ROLES[role]["agent"]]["permissions"]
            allowed = {r["resource"]: r["effect"] for r in rules if r["action"] == "shell"}
            direct = [r for r in rules if r["action"] in ("edit", "subagent") and r["effect"] == "allow"]
            self.assertEqual(direct, [dict(action="edit", resource=".workspace/proposals/*.json",
                                           effect="allow")] if role == "Architect" else [])
            for action in ("approve *", "draft *", "verifyfirst *", "preview", "review *", "build *"):
                expected = ("allow" if action == "preview" else "ask") if role == "Architect" else None
                self.assertEqual(allowed.get("python3 .herdr/orchestrator.py " + action), expected)
            if role == "Developer":
                self.assertEqual(allowed, {
                    "python3 .herdr/coordinator.py relay": "allow",
                    "python3 .herdr/coordinator.py messages": "allow",
                    "python3 .herdr/coordinator.py validate-draft": "allow",
                })
        doc = (ROOT / ".herdr/web.md").read_text()
        import sys
        sys.path.insert(0, str(ROOT / ".herdr"))
        self.addCleanup(sys.path.pop, 0)
        import specifications
        example = json.loads(re.search(r"```json\n(.+?)\n```", doc, re.S)[1])
        self.assertTrue(specifications.validate(example))
