import sharp from "sharp";
import { mkdir, readFile } from "node:fs/promises";
await mkdir("assets",{recursive:true});
// The Android launcher must always use the official navyicon.png, never navyicon2.png.
// In-app branding and the custom splash are handled separately by apply-brand-assets.mjs.
const icon=await readFile("assets/navyicon.png");
const splash=await readFile("assets/zekify-logo-v3.png");
await sharp(icon).resize(1024,1024).png().toFile("assets/icon.png");
await sharp(splash).resize(2732,2732,{fit:"contain"}).png().toFile("assets/splash.png");
console.log("Generated the original Zekify TV launcher icon and current v3 PNG splash.");
