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
- The full 1.18+ world height, **Y -64 to 319**, for Treasure Client versions that support it
  (protocol 2). ViaBackwards only gives 1.12 players Y 0 to 255, so the plugin sends
  everything below and above that itself: all blocks (1.12 blocks as their 1.12 version,
  modern ones by name), with sky and block light, compressed. Older Treasure Client versions
  keep seeing Y 0 to 255 as before.
- Chunks, light updates, single block changes and multi-block changes (pistons, explosions,
  growth ...), chunk unloads and world changes (Nether and End stay 0 to 255).
- Scanning and compressing run off the main thread on 2 small worker threads, in order per player.

## Building

`./gradlew build` (Java 21). The jar is in `build/libs/`.

## Message format (protocol 2)

Strings are a VarInt byte length plus UTF-8. The first byte of each message is its type.

Client to server, channel `treasure:hello` (after the server lists it in REGISTER):
`[1][VarInt protocol][VarInt count][count x String block name][bool last]`.
Large lists come in several messages; the last one has `last = true`.
Protocol 2 clients add `[VarInt flags]` after `last` (bit 0: can show Y -64 to 319). A
protocol-1 plugin stops reading before it, and this plugin treats a hello without it as
protocol 1, so old clients and old plugins keep working with new ones.

Server to client, channel `treasure:blocks`:

| Type | Content |
|---|---|
| 1 READY | VarInt protocol. Starts a new, empty palette. |
| 2 PALETTE | VarInt count, count x String block state (`deepslate[axis=y]`). Numbered from 1 in order. |
| 3 CHUNK | int chunkX, int chunkZ, VarInt sections; per section: byte sectionY, then runs of [VarInt length][VarInt palette number] covering 4096 blocks (index y*256 + z*16 + x). 0 = keep what's there. |
| 4 BLOCKS | VarInt count, count x [int x][int y][int z][VarInt palette number]. |
| 9 WORLD | VarInt minY, VarInt height. After READY and on every world change; tall-capable clients only. The tall world is on while it reaches below 0 or above 255. |
| 5 SECTIONS | VarInt raw length, then zlib data: int chunkX, int chunkZ, VarInt count; per section: byte sectionY, byte flags (1 blocks, 2 sky light, 4 block light, 8 light only, keep the blocks), then if 1: VarInt palette size, entries, runs of [VarInt length][VarInt palette index] over 4096 blocks; then 2048 bytes sky light and/or 2048 bytes block light. Without 1 or 8 the section is air. Only sections -4..-1 and 16..19. |
| 7 TALL BLOCKS | VarInt count, count x [int x][int y][int z][entry]. |

An entry is a VarInt: even = 1.12 block state id (block id + meta << 12) shifted left one bit;
1 = a String block state follows (a modern block the client said it can draw).
READY says protocol 2; protocol-1 clients ignore types they don't know and never get 5, 7 or 9.

Each message is kept under 30000 bytes.
