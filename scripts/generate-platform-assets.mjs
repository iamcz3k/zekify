import sharp from "sharp";
import { mkdir } from "node:fs/promises";

const source = "assets/zekify-logo-v3.png";
const metadata = await sharp(source).metadata();
if (!metadata.width || !metadata.height) throw new Error("Official Zekify logo could not be decoded.");

await mkdir("assets", { recursive: true });
await sharp(source).resize(1024, 1024, {
  fit: "contain",
  background: { r: 9, g: 10, b: 13, alpha: 1 }
}).png().toFile("assets/icon.png");
await sharp(source).resize(2732, 2732, {
  fit: "contain",
  background: { r: 9, g: 10, b: 13, alpha: 1 }
}).png().toFile("assets/splash.png");

const splashDir = "android/app/src/main/res/drawable-nodpi";
await mkdir(splashDir, { recursive: true });
await sharp(source).resize(1024, 1024, {
  fit: "contain",
  background: { r: 0, g: 0, b: 0, alpha: 0 }
}).png().toFile(splashDir + "/zekify_splash_logo.png");

console.log("Generated launcher, splash and native splash-logo assets from the repository's official Zekify logo.");
