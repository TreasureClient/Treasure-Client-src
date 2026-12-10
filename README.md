# Treasure Client server plugin

A Paper plugin for 1.21 servers that 1.12 Eaglercraft players join through ViaVersion.
Normally ViaBackwards turns every block newer than 1.12 into an old look-alike
(deepslate becomes stone, cherry leaves become pink wool, ...). With this plugin, players on
**Treasure Client** see the real blocks. Everyone else is untouched.

Written from scratch for Treasure Client (no code from other plugins).

## Server setup

1. Paper **1.21.11** (Java 21).
2. Plugins:
   - [PacketEvents](https://modrinth.com/plugin/packetevents) 2.15 or newer (required)
   - ViaVersion + ViaBackwards (so 1.12 players can join)
   - your Eaglercraft support plugin (EaglerXServer), on this server or on the proxy
   - `TreasureClientPlugin-<version>.jar` (this plugin)
3. Restart the server.

Check it with `/treasureclient` (ops): it lists the Treasure Client players and how many
modern blocks they got. In the game, `.viablocks` shows the client's side.

## What it covers now

- Every modern block the client has a model for (about 380 now: deepslate and its ores,
  tuff, calcite, copper, blackstone, amethyst, mud, moss, cherry, mangrove, bamboo planks,
  their slabs, stairs and walls ...). Blocks the client can't draw yet keep the ViaBackwards
  look-alike. The client sends its list when it joins, so new client models work without
  updating the plugin.
- Heights 0 to 255 (the 1.12 world). Below 0 needs a client update first.
- Chunks, single block changes and multi-block changes (pistons, explosions, growth ...).

## Building

`./gradlew build` (Java 21). The jar is in `build/libs/`.

## Message format (protocol 1)

Strings are a VarInt byte length plus UTF-8. The first byte of each message is its type.

Client to server, channel `treasure:hello` (after the server lists it in REGISTER):
`[1][VarInt protocol][VarInt count][count x String block name][bool last]`.
Large lists come in several messages; the last one has `last = true`.

Server to client, channel `treasure:blocks`:

| Type | Content |
|---|---|
| 1 READY | VarInt protocol. Starts a new, empty palette. |
| 2 PALETTE | VarInt count, count x String block state (`deepslate[axis=y]`). Numbered from 1 in order. |
| 3 CHUNK | int chunkX, int chunkZ, VarInt sections; per section: byte sectionY, then runs of [VarInt length][VarInt palette number] covering 4096 blocks (index y*256 + z*16 + x). 0 = keep what's there. |
| 4 BLOCKS | VarInt count, count x [int x][int y][int z][VarInt palette number]. |

Each message is kept under 30000 bytes.
