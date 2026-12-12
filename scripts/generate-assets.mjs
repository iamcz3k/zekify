import sharp from "sharp";
import { mkdir, readFile } from "node:fs/promises";
await mkdir("assets",{recursive:true});
// Preserve the exact launcher artwork restored from the original release asset.
// Use the current v3 PNG logo for the splash, not the old undersized SVG.
const icon=await readFile("assets/zekify-tv-logo.webp");
const splash=await readFile("assets/zekify-icon-v3.png");
await sharp(icon).resize(1024,1024).png().toFile("assets/icon.png");
await sharp(splash).resize(2732,2732,{fit:"contain"}).flatten({background:"#050505"}).png().toFile("assets/splash.png");
console.log("Generated the original Zekify TV launcher icon and current v3 PNG splash.");
