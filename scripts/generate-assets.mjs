import sharp from "sharp";
import { mkdir, readFile } from "node:fs/promises";
await mkdir("assets",{recursive:true});
const logoSource=await readFile("assets/zekify-tv-logo-original");
await sharp(logoSource).resize(192,192).webp({quality:92}).toFile("assets/zekify-tv-logo.webp");
const splash=await readFile("assets/zekify-splash.svg");
await sharp(logoSource).resize(1024,1024).png().toFile("assets/icon.png");
await sharp(splash).resize(2732,2732).png().toFile("assets/splash.png");
console.log("Generated launcher artwork from the original Zekify TV logo.");
