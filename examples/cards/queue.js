/**
 * States arrive faster than they can be shown. This shows what happened in each one, then the table it led to.
 * Whatever goes wrong with an animation, the table is always drawn: the game never stops because of one.
 */
export function stateQueue({ show, render, onIdle, limitMs = 5000, maxBehind = 4 }) {
  let waiting = [];
  let round = 0;
  let busy = false;

  async function showWithin(state) {
    let timer = 0;
    const limit = new Promise((resolve) => (timer = setTimeout(resolve, limitMs)));
    try {
      await Promise.race([show(state), limit]);
    } catch (error) {
      console.error(error);
    } finally {
      clearTimeout(timer);
    }
  }

  return {
    get busy() {
      return busy;
    },
    async push(state) {
      waiting.push(state);
      if (busy) return;
      busy = true;
      while (waiting.length > 0) {
        const mine = round;
        const next = waiting.shift();
        if (waiting.length < maxBehind) await showWithin(next);
        if (mine === round) render(next);
      }
      busy = false;
      onIdle();
    },
    /** Another game begins: what was waiting no longer matters. */
    clear() {
      waiting = [];
      round++;
    },
  };
}
