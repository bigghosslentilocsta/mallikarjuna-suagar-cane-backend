import { randomBytes, pbkdf2Sync, timingSafeEqual } from "node:crypto";
import { resolve } from "node:path";
import { pathToFileURL } from "node:url";
import "dotenv/config";
import express from "express";
import { rateLimit } from "express-rate-limit";
import helmet from "helmet";
import jwt from "jsonwebtoken";
import { MongoClient } from "mongodb";

const PBKDF2_ITERATIONS = 120_000;
const PBKDF2_KEY_LENGTH = 32;
const OWNER_ID = "owner";
const LEDGER_COLLECTIONS = ["clients", "transactions", "expenditures", "history"];
const ALLOWED_FIELDS = {
  clients: ["id", "name", "phone", "address", "createdAt", "creditBalance"],
  transactions: [
    "id", "clientId", "clientName", "quantity", "amount", "isPaid",
    "dateIso", "notes", "createdAt", "paidAmount"
  ],
  expenditures: ["id", "dateIso", "truckDriver", "notes", "amount", "createdAt"],
  history: ["id", "eventType", "title", "subtitle", "clientName", "amount", "dateIso", "timestamp"]
};
const OWNER_FIELDS = [
  "id", "username", "name", "businessName", "phone", "email",
  "address", "passwordHash", "passwordSalt"
];

export function hashPassword(password, salt) {
  const saltBytes = salt ? Buffer.from(salt, "base64") : randomBytes(16);
  const hash = pbkdf2Sync(password, saltBytes, PBKDF2_ITERATIONS, PBKDF2_KEY_LENGTH, "sha256");
  return {
    salt: salt ?? saltBytes.toString("base64"),
    hash: hash.toString("base64")
  };
}

function isValidPassword(password, salt, expectedHash) {
  if (typeof password !== "string" || typeof salt !== "string" || typeof expectedHash !== "string") {
    return false;
  }
  try {
    const actual = Buffer.from(hashPassword(password, salt).hash, "base64");
    const expected = Buffer.from(expectedHash, "base64");
    return actual.length === expected.length && timingSafeEqual(actual, expected);
  } catch {
    return false;
  }
}

function publicOwner(owner) {
  if (!owner) return null;
  const { _id, passwordHash, passwordSalt, ...profile } = owner;
  return profile;
}

function validString(value, maxLength = 500) {
  return typeof value === "string" && value.length <= maxLength;
}

function validSnapshot(snapshot) {
  if (!snapshot || typeof snapshot !== "object" || Array.isArray(snapshot)) return false;
  if (!snapshot.owner || typeof snapshot.owner !== "object") return false;
  if (!validString(snapshot.owner.username, 128) || !validString(snapshot.owner.passwordHash, 256) ||
      !validString(snapshot.owner.passwordSalt, 128)) return false;
  return LEDGER_COLLECTIONS.every((name) =>
    Array.isArray(snapshot[name]) &&
    snapshot[name].length <= 100_000 &&
    snapshot[name].every((item) => item && typeof item === "object" && validString(item.id, 128))
  );
}

function pickFields(value, fields) {
  return Object.fromEntries(fields.filter((field) => field in value).map((field) => [field, value[field]]));
}

export function createApp({ db, jwtSecret }) {
  if (!db || !jwtSecret) throw new Error("MongoDB database and JWT secret are required.");

  const app = express();
  app.disable("x-powered-by");
  app.set("trust proxy", 1);
  app.use(helmet());
  app.use(express.json({ limit: "4mb" }));

  app.get("/health", async (_req, res) => {
    try {
      await db.command({ ping: 1 });
      res.json({ status: "ok" });
    } catch {
      res.status(503).json({ error: "Database unavailable." });
    }
  });

  app.post(
    "/api/auth/login",
    rateLimit({ windowMs: 15 * 60 * 1000, limit: 10, standardHeaders: true, legacyHeaders: false }),
    async (req, res) => {
      const { username, password } = req.body ?? {};
      if (!validString(username, 128) || !validString(password, 1024)) {
        return res.status(400).json({ error: "Username and password are required." });
      }

      const owner = await db.collection("owner_accounts").findOne({ _id: OWNER_ID });
      if (!owner || owner.username.toLowerCase() !== username.trim().toLowerCase() ||
          !isValidPassword(password, owner.passwordSalt, owner.passwordHash)) {
        return res.status(401).json({ error: "Invalid username or password." });
      }

      const token = jwt.sign({ sub: OWNER_ID }, jwtSecret, { expiresIn: "30d" });
      return res.json({ token, owner: publicOwner(owner) });
    }
  );

  app.use("/api", (req, res, next) => {
    const header = req.get("authorization") ?? "";
    const [scheme, token] = header.split(" ");
    if (scheme !== "Bearer" || !token) {
      return res.status(401).json({ error: "Authentication required." });
    }
    try {
      const payload = jwt.verify(token, jwtSecret);
      if (payload.sub !== OWNER_ID) throw new Error("Invalid owner.");
      req.ownerId = OWNER_ID;
      return next();
    } catch {
      return res.status(401).json({ error: "Session expired. Sign in again." });
    }
  });

  app.get("/api/sync/snapshot", async (req, res) => {
    const owner = await db.collection("owner_accounts").findOne({ _id: req.ownerId });
    const snapshot = { owner: owner ? pickFields(owner, OWNER_FIELDS) : null };
    for (const name of LEDGER_COLLECTIONS) {
      snapshot[name] = await db.collection(name)
        .find({ ownerId: req.ownerId }, { projection: { _id: 0, ownerId: 0 } })
        .toArray();
    }
    return res.json({ snapshot, syncedAt: Date.now() });
  });

  app.put("/api/sync/snapshot", async (req, res) => {
    const { snapshot } = req.body ?? {};
    if (!validSnapshot(snapshot)) {
      return res.status(400).json({ error: "Invalid ledger snapshot." });
    }

    const session = db.client.startSession();
    try {
      await session.withTransaction(async () => {
        const ownerFields = pickFields(snapshot.owner, OWNER_FIELDS);
        delete ownerFields.id;
        await db.collection("owner_accounts").updateOne(
          { _id: req.ownerId },
          { $set: ownerFields },
          { upsert: true, session }
        );

        for (const name of LEDGER_COLLECTIONS) {
          const collection = db.collection(name);
          await collection.deleteMany({ ownerId: req.ownerId }, { session });
          if (snapshot[name].length > 0) {
            await collection.insertMany(
              snapshot[name].map((item) => ({
                ...pickFields(item, ALLOWED_FIELDS[name]),
                ownerId: req.ownerId
              })),
              { session }
            );
          }
        }
      });
      return res.json({ syncedAt: Date.now() });
    } finally {
      await session.endSession();
    }
  });

  app.use((err, _req, res, _next) => {
    console.error("API request failed:", err.message);
    if (res.headersSent) return;
    res.status(500).json({ error: "Server error. Please retry synchronization." });
  });

  return app;
}

async function seedInitialOwner(db) {
  const collection = db.collection("owner_accounts");
  const existing = await collection.findOne({ _id: OWNER_ID });
  if (existing) return;

  const username = process.env.INITIAL_OWNER_USERNAME?.trim();
  const password = process.env.INITIAL_OWNER_PASSWORD;
  if (!username || !password || password.length < 8) {
    throw new Error("Set INITIAL_OWNER_USERNAME and an INITIAL_OWNER_PASSWORD of at least 8 characters.");
  }

  const { salt, hash } = hashPassword(password);
  await collection.insertOne({
    _id: OWNER_ID,
    id: 1,
    username,
    name: "Owner",
    businessName: "Mallikarjuna Sugarcane Suppliers",
    phone: "",
    email: "",
    address: "",
    passwordHash: hash,
    passwordSalt: salt
  });
}

async function main() {
  const { MONGODB_URI: uri, MONGODB_DATABASE: databaseName, JWT_SECRET: jwtSecret } = process.env;
  if (!uri || !databaseName || !jwtSecret || jwtSecret.length < 32) {
    throw new Error("Set MONGODB_URI, MONGODB_DATABASE, and a JWT_SECRET of at least 32 characters.");
  }

  const client = new MongoClient(uri, { serverSelectionTimeoutMS: 15_000 });
  await client.connect();
  const db = client.db(databaseName);
  await seedInitialOwner(db);

  const port = Number(process.env.PORT ?? 8080);
  const server = createApp({ db, jwtSecret }).listen(port, "0.0.0.0", () => {
    console.log(`Atlas API listening on port ${port}`);
  });

  const shutdown = async () => {
    server.close();
    await client.close();
    process.exit(0);
  };
  process.on("SIGTERM", shutdown);
  process.on("SIGINT", shutdown);
}

if (process.argv[1] && import.meta.url === pathToFileURL(resolve(process.argv[1])).href) {
  main().catch((error) => {
    console.error(error.message);
    process.exit(1);
  });
}
