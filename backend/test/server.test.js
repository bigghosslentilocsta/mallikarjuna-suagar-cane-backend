import assert from "node:assert/strict";
import { once } from "node:events";
import test from "node:test";
import { createApp, hashPassword } from "../src/server.js";

function createMemoryDatabase(owner) {
  const documents = new Map([
    ["owner_accounts", [owner]],
    ["clients", []],
    ["transactions", []],
    ["expenditures", []],
    ["history", []]
  ]);
  const db = {
    client: {
      startSession: () => ({
        withTransaction: async (operation) => operation(),
        endSession: async () => {}
      })
    },
    command: async () => ({ ok: 1 }),
    collection(name) {
      const entries = documents.get(name) ?? [];
      documents.set(name, entries);
      return {
        findOne: async (filter) => entries.find((item) => item._id === filter._id) ?? null,
        find: (filter) => ({
          toArray: async () => entries.filter((item) => item.ownerId === filter.ownerId)
            .map(({ _id, ownerId, ...item }) => item)
        }),
        updateOne: async (filter, update) => {
          const index = entries.findIndex((item) => item._id === filter._id);
          if (index >= 0) entries[index] = { ...entries[index], ...update.$set };
          else if (update.$setOnInsert) entries.push({ _id: filter._id, ...update.$setOnInsert });
          return { acknowledged: true };
        },
        deleteMany: async (filter) => {
          const retained = entries.filter((item) => item.ownerId !== filter.ownerId);
          entries.splice(0, entries.length, ...retained);
          return { acknowledged: true };
        },
        insertMany: async (items) => {
          entries.push(...items);
          return { acknowledged: true };
        }
      };
    }
  };
  return db;
}

async function withServer(app, run) {
  const server = app.listen(0, "127.0.0.1");
  await once(server, "listening");
  const address = server.address();
  try {
    await run(`http://127.0.0.1:${address.port}`);
  } finally {
    server.close();
    await once(server, "close");
  }
}

test("owner authentication and authenticated snapshot round-trip", async () => {
  const credentials = hashPassword("owner-password-2026");
  const db = createMemoryDatabase({
    _id: "owner",
    id: 1,
    username: "admin",
    name: "Owner",
    businessName: "Mallikarjuna Sugarcane Suppliers",
    phone: "",
    email: "",
    address: "",
    passwordHash: credentials.hash,
    passwordSalt: credentials.salt
  });
  const app = createApp({ db, jwtSecret: "test-secret-with-at-least-32-characters" });

  await withServer(app, async (baseUrl) => {
    const badLogin = await fetch(`${baseUrl}/api/auth/login`, {
      method: "POST",
      headers: { "content-type": "application/json" },
      body: JSON.stringify({ username: "admin", password: "wrong-password" })
    });
    assert.equal(badLogin.status, 401);

    const login = await fetch(`${baseUrl}/api/auth/login`, {
      method: "POST",
      headers: { "content-type": "application/json" },
      body: JSON.stringify({ username: "admin", password: "owner-password-2026" })
    });
    assert.equal(login.status, 200);
    const { token } = await login.json();

    const snapshot = {
      owner: {
        id: 1,
        username: "admin",
        name: "Owner",
        businessName: "Mallikarjuna Sugarcane Suppliers",
        phone: "",
        email: "",
        address: "",
        passwordHash: credentials.hash,
        passwordSalt: credentials.salt
      },
      clients: [{ id: "client-1", name: "Client", phone: "123", address: "", createdAt: 1, creditBalance: 0 }],
      transactions: [],
      expenditures: [],
      history: []
    };

    const unauthorized = await fetch(`${baseUrl}/api/sync/snapshot`);
    assert.equal(unauthorized.status, 401);

    const write = await fetch(`${baseUrl}/api/sync/snapshot`, {
      method: "PUT",
      headers: {
        authorization: `Bearer ${token}`,
        "content-type": "application/json"
      },
      body: JSON.stringify({ snapshot })
    });
    assert.equal(write.status, 200);

    const read = await fetch(`${baseUrl}/api/sync/snapshot`, {
      headers: { authorization: `Bearer ${token}` }
    });
    assert.equal(read.status, 200);
    const response = await read.json();
    assert.equal(response.snapshot.clients[0].id, "client-1");
    assert.equal(response.snapshot.owner.passwordHash, credentials.hash);
  });
});
