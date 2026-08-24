/**
 * Client-side RSA signing — mirrors com.dhiraj.blockchain_voting.service.CryptoService
 * exactly, so a signature produced here verifies on the backend:
 *
 *   algorithm:        RSA-2048
 *   signature scheme:  SHA256withRSA  ==  Web Crypto "RSASSA-PKCS1-v1_5" + SHA-256
 *   private key encoding: PKCS8 — the exact base64 the voter was issued at registration
 *
 * The private key never leaves this module as anything but a non-extractable
 * CryptoKey (see `extractable: false` below) and is never sent to the server
 * or persisted anywhere in the app.
 */

function base64ToArrayBuffer(base64: string): ArrayBuffer {
  const binary = atob(base64.trim());
  const bytes = new Uint8Array(binary.length);
  for (let i = 0; i < binary.length; i++) {
    bytes[i] = binary.charCodeAt(i);
  }
  return bytes.buffer;
}

function arrayBufferToBase64(buffer: ArrayBuffer): string {
  const bytes = new Uint8Array(buffer);
  let binary = "";
  for (let i = 0; i < bytes.byteLength; i++) {
    binary += String.fromCharCode(bytes[i]);
  }
  return btoa(binary);
}

export class SigningError extends Error {
  constructor(message: string) {
    super(message);
    this.name = "SigningError";
  }
}

/**
 * Builds the exact payload string the backend signs and verifies against:
 * VotingService#castVote constructs `voterId:electionId:candidateId`.
 */
export function buildVotePayload(voterId: string, electionId: string, candidateId: string): string {
  return `${voterId}:${electionId}:${candidateId}`;
}

/**
 * Signs `payload` with the voter's base64-PKCS8 RSA private key and returns
 * a base64-encoded signature ready to send as CastVoteRequest.digitalSignature.
 */
export async function signVotePayload(payload: string, privateKeyBase64: string): Promise<string> {
  if (!window.crypto?.subtle) {
    throw new SigningError(
      "This browser doesn't support the Web Crypto API needed to sign your vote. Try a modern browser over HTTPS or localhost."
    );
  }

  let keyData: ArrayBuffer;
  try {
    keyData = base64ToArrayBuffer(privateKeyBase64);
  } catch {
    throw new SigningError(
      "That doesn't look like a valid key. Check you pasted the entire base64 string with nothing missing."
    );
  }

  let cryptoKey: CryptoKey;
  try {
    cryptoKey = await window.crypto.subtle.importKey(
      "pkcs8",
      keyData,
      { name: "RSASSA-PKCS1-v1_5", hash: "SHA-256" },
      false,
      ["sign"]
    );
  } catch {
    throw new SigningError(
      "Could not read this key. Make sure it's the exact private key file from registration, unmodified."
    );
  }

  const encodedPayload = new TextEncoder().encode(payload);
  const signatureBuffer = await window.crypto.subtle.sign(
    { name: "RSASSA-PKCS1-v1_5" },
    cryptoKey,
    encodedPayload
  );

  return arrayBufferToBase64(signatureBuffer);
}