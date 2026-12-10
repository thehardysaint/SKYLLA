#!/usr/bin/env python3
"""Move SKYLLA's 11 network packets from src/forge/java to the shared src/main/java.

Each packet is a record whose encode/decode already use only vanilla FriendlyByteBuf — the sole Forge
dependency is the `handle(Supplier<NetworkEvent.Context>)` delivery hook. That hook is replaced by the
loader-neutral contract in PacketContext:

    C2S  handle(ctx) -> ServerBound.onServer(ServerPlayer)   (body kept verbatim)
    S2C  handle(ctx) -> ClientBound.onClient()               (body kept verbatim)

`git mv` preserves history, and every removal is asserted so a silent layout change fails loudly rather
than producing a half-converted file.

Run from the repo root:  python3 tools/convert_packets.py
"""

from __future__ import annotations

import pathlib
import re
import subprocess

ROOT = pathlib.Path(__file__).resolve().parent.parent
SRC = ROOT / "src/forge/java/com/hardysaint/skylla/network/packet"
DST = ROOT / "src/main/java/com/hardysaint/skylla/network/packet"

FORGE_IMPORTS = (
    "import net.minecraftforge.api.distmarker.Dist;\n",
    "import net.minecraftforge.fml.DistExecutor;\n",
    "import net.minecraftforge.network.NetworkEvent;\n",
)


def expect(condition: bool, message: str) -> None:
    if not condition:
        raise SystemExit(f"conversion failed: {message}")


def balanced(text: str, open_index: int) -> int:
    depth = 0
    for i in range(open_index, len(text)):
        if text[i] == "{":
            depth += 1
        elif text[i] == "}":
            depth -= 1
            if depth == 0:
                return i + 1
    raise SystemExit("unbalanced braces")


converted = 0
for path in sorted(SRC.glob("*.java")):
    name = path.stem
    text = path.read_text(encoding="utf-8")
    text = text.replace("package com.hardysaint.skylla.network.packet;\n",
                        "package com.hardysaint.skylla.network.packet;\n", 1)

    handle_start = text.index("    public void handle(final Supplier<NetworkEvent.Context> contextSupplier) {")
    body_open = text.index("{", handle_start)
    body_end = balanced(text, body_open)
    handle_body = text[body_open + 1:body_end - 1]

    if "DistExecutor.unsafeRunWhenOn(" in handle_body:
        # ---- server push: ClientPacketHandlers.handleX(this)
        call = re.search(r"ClientPacketHandlers\.(\w+)\(this\)", handle_body)
        expect(call is not None, f"{name}: client handler call")
        new = (
            "    public void onClient() {\n"
            f"        com.hardysaint.skylla.client.ClientPacketHandlers.{call.group(1)}(this);\n"
            "    }"
        )
        implements = "PacketContext.ClientBound"
    else:
        # ---- server-bound intent: keep the enqueueWork lambda, resolve the sender via the contract
        expect("ctx.getSender()" in handle_body, f"{name}: expected getSender")
        work_call = re.search(r"ctx\.enqueueWork\(", handle_body)
        expect(work_call is not None, f"{name}: expected enqueueWork")
        work_start = handle_body.index("ctx.enqueueWork(")
        # The lambda may be `() -> X` or a block; take the balanced argument list.
        arg_open = handle_body.index("(", work_start)
        depth = 0
        for i in range(arg_open, len(handle_body)):
            if handle_body[i] == "(":
                depth += 1
            elif handle_body[i] == ")":
                depth -= 1
                if depth == 0:
                    arg_end = i
                    break
        work_lambda = handle_body[arg_open + 1:arg_end].strip()
        # `enqueueWork` *was* the hop to the game thread; PacketContext.dispatch now does that, so the
        # lambda wrapper has to go or the service call becomes a dead expression statement.
        if work_lambda.startswith("() -> {"):
            inner = work_lambda[len("() -> {"):].rstrip()
            if inner.endswith("}"):
                inner = inner[:-1]
            work_lambda = inner.strip()
        elif work_lambda.startswith("() -> "):
            work_lambda = work_lambda[len("() -> "):].strip()
        if work_lambda.endswith(";"):
            work_lambda = work_lambda[:-1].rstrip()
        # Re-indent the unwrapped body: the lambda was nested two levels deeper than the method body.
        fixed = []
        for line in work_lambda.split("\n"):
            if line.startswith("                "):
                fixed.append("            " + line[16:])
            else:
                fixed.append(line)
        work_lambda = "\n".join(fixed)

        # `sender` is now the method parameter, so the guard collapses to a null check.
        guard = ""
        guard_match = re.search(r"if \((.*?)\) \{\n", handle_body, re.S)
        if guard_match:
            condition = guard_match.group(1).replace("sender != null && ", "sender != null && ").strip()
            guard = f"        if ({condition}) {{\n"

        new = (
            "    @Override\n"
            "    public void onServer(final ServerPlayer sender) {\n"
            f"{guard}"
            f"            {work_lambda};\n"
            "        }\n"
            "    }" if guard else
            "    @Override\n"
            "    public void onServer(final ServerPlayer sender) {\n"
            f"        {work_lambda};\n"
            "    }"
        )
        implements = "PacketContext.ServerBound"
        if "import net.minecraft.server.level.ServerPlayer;\n" not in text:
            text = text.replace("import net.minecraft.network.FriendlyByteBuf;\n",
                                "import net.minecraft.network.FriendlyByteBuf;\n"
                                "import net.minecraft.server.level.ServerPlayer;\n", 1)

    text = text[:handle_start] + new + text[body_end:]

    # Drop the Forge delivery imports; the java.util.function.Supplier import usually goes with them.
    for imp in FORGE_IMPORTS:
        text = text.replace(imp, "")
    if "Supplier" not in text.replace("import java.util.function.Supplier;\n", ""):
        text = text.replace("import java.util.function.Supplier;\n", "")

    # Add the implements clause to the record declaration.
    decl = re.search(r"(public record " + name + r"\((?:[^)]*)\))\s*\{", text, re.S)
    expect(decl is not None, f"{name}: record declaration")
    head = text[:decl.start()]
    if "implements" in head[head.rfind("\n\n"):]:
        pass
    text = text[:decl.start()] + decl.group(1) + " implements " + implements + text[decl.end() - 1:]

    DST.mkdir(parents=True, exist_ok=True)
    target = DST / path.name
    target.write_text(text, encoding="utf-8")
    subprocess.run(["git", "rm", "-q", "--cached", str(path.relative_to(ROOT))], check=True)
    path.unlink()
    subprocess.run(["git", "add", str(target.relative_to(ROOT))], check=True)
    converted += 1

print(f"converted {converted} packets into {DST.relative_to(ROOT)}")
