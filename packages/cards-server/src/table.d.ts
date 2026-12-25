// Types of the table engine shared with the app (examples/cards/table.js, plain JavaScript).
declare module '*/examples/cards/table.js' {
  export interface Seat {
    id: number;
    name: string;
    bot: boolean;
    away: boolean;
    left: boolean;
    wins: number;
  }
  export interface Table {
    seats: Seat[];
    game: {
      players: { id: number; hand: unknown[] }[];
      turn: number;
      winner: number | null;
    } | null;
    turnMs: number;
  }
  export interface GameEvent {
    e: string;
    [key: string]: unknown;
  }
  export interface Action {
    type: string;
    [key: string]: unknown;
  }
  type Random = () => number;
  export function newTable(options?: { turnMs?: number }): Table;
  export function addSeat(table: Table, seat: { name: string; bot?: boolean }): Seat;
  export function leave(table: Table, id: number, now: number, random: Random): void;
  export function setAway(
    table: Table,
    id: number,
    away: boolean,
    now: number,
    random: Random,
  ): void;
  export function act(
    table: Table,
    id: number,
    action: Action,
    now: number,
    random: Random,
  ): GameEvent[];
  export function tick(table: Table, now: number, random: Random): GameEvent[];
  export function nextAt(table: Table): number | null;
  export function viewFor(table: Table, id: number, now: number): Record<string, unknown>;
  export function eventsFor(table: Table, events: GameEvent[], id: number): GameEvent[];
}
