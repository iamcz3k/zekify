import sharp from "sharp";
import { mkdir } from "node:fs/promises";

const source = "assets/zekify-logo-v3.png";
await mkdir("assets", { recursive: true });
await sharp(source).resize(1024, 1024, { fit: "contain", background: { r: 9, g: 10, b: 13, alpha: 1 } }).png().toFile("assets/icon.png");
await sharp(source).resize(2732, 2732, { fit: "contain", background: { r: 9, g: 10, b: 13, alpha: 1 } }).png().toFile("assets/splash.png");
console.log("Generated platform launcher and splash assets from the repository's official Zekify logo.");
