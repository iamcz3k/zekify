import sharp from "sharp";
import { mkdir, readFile } from "node:fs/promises";
await mkdir("assets",{recursive:true});
// Use the full-resolution v3 PNG assets from the current Zekify logo source.
// The launcher mark is rendered edge-to-edge on black; the splash uses the
// dedicated logo PNG rather than the undersized hand-built SVG.
const icon=await readFile("assets/zekify-icon-v3.png");
const logo=await readFile("assets/zekify-logo-v3.png");
await sharp(icon).resize(1024,1024,{fit:"contain"}).flatten({background:"#050505"}).png().toFile("assets/icon.png");
await sharp(logo).resize(2732,2732,{fit:"contain"}).flatten({background:"#050505"}).png().toFile("assets/splash.png");
console.log("Generated full-size Zekify v3 launcher icon and splash artwork from the current PNG assets.");
