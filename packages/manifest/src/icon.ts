import { fail, ok, type Result } from './result.ts';

// docs/specs/package-format.md#fields (icon)
const MIN_ICON_PIXELS = 192;
const PNG_SIGNATURE = Buffer.from([0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a]);
const IHDR_WIDTH_OFFSET = 16;
const IHDR_HEIGHT_OFFSET = 20;
const MIN_PNG_BYTES = 24;

/** The icon must be a square PNG of at least 192×192. */
export function checkIcon(content: Uint8Array): Result<Uint8Array> {
  const bytes = Buffer.from(content.buffer, content.byteOffset, content.byteLength);
  const isPng =
    bytes.length >= MIN_PNG_BYTES &&
    bytes.subarray(0, PNG_SIGNATURE.length).equals(PNG_SIGNATURE) &&
    bytes.toString('latin1', 12, 16) === 'IHDR';
  if (!isPng) return fail('E_PKG_BAD_ICON', 'Icon is not a PNG');
  const width = bytes.readUInt32BE(IHDR_WIDTH_OFFSET);
  const height = bytes.readUInt32BE(IHDR_HEIGHT_OFFSET);
  if (width !== height || width < MIN_ICON_PIXELS) {
    return fail(
      'E_PKG_BAD_ICON',
      `Icon must be square and at least 192×192, got ${String(width)}×${String(height)}`,
    );
  }
  return ok(content);
}
