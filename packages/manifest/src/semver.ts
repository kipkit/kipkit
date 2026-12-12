// https://semver.org/#spec-item-11 (build metadata is ignored)
const NUMERIC = /^\d+$/;

function splitVersion(version: string): { core: number[]; preRelease: string[] } {
  const [withoutBuild = ''] = version.split('+');
  const dash = withoutBuild.indexOf('-');
  const core = dash === -1 ? withoutBuild : withoutBuild.slice(0, dash);
  const preRelease = dash === -1 ? [] : withoutBuild.slice(dash + 1).split('.');
  return { core: core.split('.').map(Number), preRelease };
}

function compareIdentifiers(left: string, right: string): number {
  const isLeftNumeric = NUMERIC.test(left);
  const isRightNumeric = NUMERIC.test(right);
  if (isLeftNumeric && isRightNumeric) return Math.sign(Number(left) - Number(right));
  if (isLeftNumeric !== isRightNumeric) return isLeftNumeric ? -1 : 1;
  return left < right ? -1 : left > right ? 1 : 0;
}

function comparePreRelease(left: string[], right: string[]): number {
  if (left.length === 0 || right.length === 0) return Math.sign(right.length - left.length);
  for (let index = 0; index < Math.min(left.length, right.length); index++) {
    const order = compareIdentifiers(left[index] ?? '', right[index] ?? '');
    if (order !== 0) return order;
  }
  return Math.sign(left.length - right.length);
}

/** SemVer 2.0 precedence of two valid versions: negative, zero or positive. */
export function compareVersions(left: string, right: string): number {
  const a = splitVersion(left);
  const b = splitVersion(right);
  for (let index = 0; index < 3; index++) {
    const order = Math.sign((a.core[index] ?? 0) - (b.core[index] ?? 0));
    if (order !== 0) return order;
  }
  return comparePreRelease(a.preRelease, b.preRelease);
}
