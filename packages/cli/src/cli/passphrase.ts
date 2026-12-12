import { createInterface } from 'node:readline';

async function readLineFromPipe(): Promise<string> {
  const lines = createInterface({ input: process.stdin });
  for await (const line of lines) {
    lines.close();
    return line;
  }
  return '';
}

function readHiddenLine(prompt: string): Promise<string> {
  return new Promise((resolve) => {
    let value = '';
    process.stderr.write(prompt);
    process.stdin.setRawMode(true);
    process.stdin.resume();
    const onData = (chunk: Buffer): void => {
      for (const character of chunk.toString('utf8')) {
        if (character === '\r' || character === '\n' || character === '\u0004') {
          process.stdin.setRawMode(false);
          process.stdin.pause();
          process.stdin.off('data', onData);
          process.stderr.write('\n');
          resolve(value);
          return;
        }
        if (character === '\u0003') process.exit(130);
        value =
          character === '\u007f' || character === '\b' ? value.slice(0, -1) : value + character;
      }
    };
    process.stdin.on('data', onData);
  });
}

/** Asks for a passphrase without echo on a terminal, or reads one line from piped stdin. */
export function readPassphrase(prompt: string): Promise<string> {
  return process.stdin.isTTY ? readHiddenLine(prompt) : readLineFromPipe();
}
