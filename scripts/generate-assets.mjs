import sharp from "sharp";
import { mkdir, readFile } from "node:fs/promises";
await mkdir("assets",{recursive:true});
// Use the checked-in SVG as the canonical source for both generated assets.
// The legacy WebP logo is truncated and cannot be decoded reliably by Sharp.
const artwork=await readFile("assets/zekify-splash.svg");
await sharp(artwork).resize(1024,1024).png().toFile("assets/icon.png");
await sharp(artwork).resize(2732,2732).png().toFile("assets/splash.png");
console.log("Generated Zekify TV logo app icon and splash artwork from canonical SVG.");
