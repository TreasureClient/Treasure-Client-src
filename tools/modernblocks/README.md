# Modern blocks table

Makes `ViaGenData.java` (states, light, shapes), `tcblocks/models.bin` (faces), the textures, flat item
models and names for the general modern blocks (`BlockViaGen`), in the WASM and JS repos at once.

Work in an empty folder next to the two repos (`treasure-client-src`, `treasure-client-src-JS`):

1. Compile `Dump.java`, `Special.java` (and `Layers.java`, only for looking things up) against an unobfuscated Minecraft jar
   (26.1 or newer) and run them: they write `dump263.txt` (every block state) and `special.txt` (blocks drawn by code).
2. Unpack that jar's `assets` and `data/minecraft/tags/block` into `a263/`, and list the 1.21.11 block
   names in `n12111.txt`.
3. `python gen.py` is a dry run, `python gen.py write` writes into both repos.

Block ids come from the order of the list. Ids are only used on this client (servers send names), but
singleplayer worlds save them, so add new blocks at the end.
