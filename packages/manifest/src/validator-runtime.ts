// The two helpers the generated validators call (what ajv resolves with `require`), written
// out so the validators need no CommonJS and run where `new Function` is forbidden.

/** Length in code points, as ajv counts it for `minLength` and `maxLength`. */
export function ucs2length(text: string): number {
  let length = 0;
  for (let index = 0; index < text.length; index++) {
    length++;
    const isHighSurrogate = (text.charCodeAt(index) & 0xfc00) === 0xd800;
    if (isHighSurrogate && (text.charCodeAt(index + 1) & 0xfc00) === 0xdc00) index++;
  }
  return length;
}

/** Deep equality of two JSON values (`const`, `enum`, `uniqueItems`). */
export function equal(left: unknown, right: unknown): boolean {
  if (left === right) return true;
  if (typeof left !== 'object' || typeof right !== 'object' || left === null || right === null) {
    return false;
  }
  if (Array.isArray(left) !== Array.isArray(right)) return false;
  const leftRecord = left as Record<string, unknown>;
  const rightRecord = right as Record<string, unknown>;
  const keys = Object.keys(leftRecord);
  if (keys.length !== Object.keys(rightRecord).length) return false;
  return keys.every(
    (key) => Object.hasOwn(rightRecord, key) && equal(leftRecord[key], rightRecord[key]),
  );
}
