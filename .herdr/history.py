"""Preview shareable conversation text. Never stage, publish or replay it."""
import argparse
import re
from orchestrator import ROLES, api, locked, validate


def transcript(messages):
    parts = []
    for message in reversed(messages):
        if message["type"] == "user":
            text = message["text"]
        elif message["type"] == "assistant" and message.get("finish") == "stop":
            text = "\n".join(c["text"] for c in message["content"] if c["type"] == "text")
        else:
            continue
        if re.search(r"(?i)(?:/Users/|/home/|ses_|sk-[\w-]{10,}|-----BEGIN |bearer\s+|"
                     r"(?:password|secret|token|api[_-]?key)\s*[:=])", text):
            raise ValueError("Potential sensitive text. Write a reviewed summary manually.")
        parts.append("### " + message["type"].title() + "\n\n" + text.strip())
    return "\n\n".join(parts) + "\n"


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__, allow_abbrev=False)
    parser.add_argument("role", choices=ROLES)
    parser.add_argument("--limit", type=int, default=20)
    args = parser.parse_args()
    if not 1 <= args.limit <= 100:
        parser.error("Use 1–100 recent messages")
    try:
        with locked() as state:
            sid = validate(state, args.role)["id"]
        messages = api("get", f"session/{sid}/message?order=desc&limit={args.limit}")
        print(transcript(messages), end="")
    except (KeyError, ValueError) as error:
        raise SystemExit(str(error))
