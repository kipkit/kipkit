const ALPHABET = 'ABCDEFGHIJKLMNOPQRSTUVWXYZ234567';
const BITS_PER_CHARACTER = 5;

/** RFC 4648 Base32 without padding. */
export function encodeBase32(bytes: Uint8Array): string {
  let output = '';
  let buffer = 0;
  let bufferedBits = 0;
  for (const byte of bytes) {
    buffer = (buffer << 8) | byte;
    bufferedBits += 8;
    while (bufferedBits >= BITS_PER_CHARACTER) {
      bufferedBits -= BITS_PER_CHARACTER;
      output += ALPHABET.charAt((buffer >>> bufferedBits) & 0x1f);
    }
    buffer &= (1 << bufferedBits) - 1;
  }
  if (bufferedBits > 0) {
    output += ALPHABET.charAt((buffer << (BITS_PER_CHARACTER - bufferedBits)) & 0x1f);
  }
  return output;
}
