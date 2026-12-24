// TypeScript port of dropbox_crypto_reference.mjs for the FocusAnchor app (browser WebCrypto).
// Byte-compatible with dropbox_crypto.py on the laptop; algorithm, parameters, field names, and encodings match verbatim.
//
// key:       PBKDF2-HMAC-SHA256(passphrase, salt, iterations) -> AES-GCM 256 key (non-extractable)
// envelope:  {"v":1,"alg":"AES-256-GCM","key_id":"…","iv":base64(12 bytes),"ct":base64(ciphertext+16-byte tag)}
// plaintext: gzip(UTF-8 JSON); additional data "pkm-dropbox-v1"

export interface DropboxKeyInfo {
  v: number;
  kdf: string;
  iterations: number;
  salt: string;
  key_id: string;
  check: string;
}

export interface DropboxEnvelope {
  v: number;
  alg: string;
  key_id: string;
  iv: string;
  ct: string;
}

const AAD = new TextEncoder().encode("pkm-dropbox-v1");
const CHECK = "pkm-dropbox-ok";

const b64e = (bytes: ArrayBuffer | Uint8Array): string => {
  let s = "";
  const a = bytes instanceof Uint8Array ? bytes : new Uint8Array(bytes);
  for (let i = 0; i < a.length; i += 0x8000) {
    s += String.fromCharCode(...a.subarray(i, i + 0x8000));
  }
  return btoa(s);
};

const b64d = (s: string): Uint8Array<ArrayBuffer> =>
  Uint8Array.from(atob(s), (c) => c.charCodeAt(0));

async function pipe(
  bytes: Uint8Array<ArrayBuffer>,
  stream: GenericTransformStream
): Promise<Uint8Array<ArrayBuffer>> {
  const out = new Blob([bytes]).stream().pipeThrough(stream);
  return new Uint8Array(await new Response(out).arrayBuffer());
}

const gzip = (bytes: Uint8Array<ArrayBuffer>): Promise<Uint8Array<ArrayBuffer>> =>
  pipe(bytes, new CompressionStream("gzip"));

const gunzip = (bytes: Uint8Array<ArrayBuffer>): Promise<Uint8Array<ArrayBuffer>> =>
  pipe(bytes, new DecompressionStream("gzip"));

export async function deriveKey(
  passphrase: string,
  keyinfo: Pick<DropboxKeyInfo, "salt" | "iterations">
): Promise<CryptoKey> {
  const base = await crypto.subtle.importKey(
    "raw",
    new TextEncoder().encode(passphrase),
    "PBKDF2",
    false,
    ["deriveKey"]
  );
  return crypto.subtle.deriveKey(
    {
      name: "PBKDF2",
      hash: "SHA-256",
      salt: b64d(keyinfo.salt),
      iterations: keyinfo.iterations,
    },
    base,
    { name: "AES-GCM", length: 256 },
    false /* non-extractable: store the CryptoKey in IndexedDB */,
    ["encrypt", "decrypt"]
  );
}

export async function seal(
  key: CryptoKey,
  keyId: string,
  obj: unknown
): Promise<string> {
  const iv = crypto.getRandomValues(new Uint8Array(12));
  const pt = await gzip(new TextEncoder().encode(JSON.stringify(obj)));
  const ct = await crypto.subtle.encrypt(
    { name: "AES-GCM", iv, additionalData: AAD, tagLength: 128 },
    key,
    pt
  );
  return JSON.stringify({
    v: 1,
    alg: "AES-256-GCM",
    key_id: keyId,
    iv: b64e(iv),
    ct: b64e(ct),
  });
}

export async function open<T = unknown>(key: CryptoKey, text: string): Promise<T> {
  const e = JSON.parse(text) as DropboxEnvelope;
  if (e.v !== 1 || e.alg !== "AES-256-GCM") {
    throw new Error("unknown envelope format");
  }
  const pt = await crypto.subtle.decrypt(
    { name: "AES-GCM", iv: b64d(e.iv), additionalData: AAD, tagLength: 128 },
    key,
    b64d(e.ct)
  ); // throws on a wrong key or a tampered file
  return JSON.parse(
    new TextDecoder().decode(await gunzip(new Uint8Array(pt)))
  ) as T;
}

// Returns the key if the passphrase is right, throws otherwise.
export async function unlock(
  passphrase: string,
  keyinfo: DropboxKeyInfo
): Promise<CryptoKey> {
  const key = await deriveKey(passphrase, keyinfo);
  const ok = await open<{ check?: unknown }>(key, keyinfo.check).then(
    (o) => o.check === CHECK,
    () => false
  );
  if (!ok) throw new Error("Wrong drop box passphrase");
  return key;
}

// Git blob sha of a file's text, as the laptop index and the drop box packages report it.
export async function gitBlobSha(text: string): Promise<string> {
  const body = new TextEncoder().encode(text);
  const head = new TextEncoder().encode(`blob ${body.length}\0`);
  const all = new Uint8Array(head.length + body.length);
  all.set(head);
  all.set(body, head.length);
  const h = new Uint8Array(await crypto.subtle.digest("SHA-1", all));
  return [...h].map((b) => b.toString(16).padStart(2, "0")).join("");
}
