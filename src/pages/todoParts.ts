import type { TodoItem } from '../lib/types';
import { diffDays, fmtDay } from '../lib/util';

export function dueLabel(t: TodoItem, today: string) {
  if (t.status === 'done') return 'Done';
  if (!t.due_date) return 'No date';
  const d = diffDays(today, t.due_date);
  if (d < 0) return `Overdue · ${fmtDay(t.due_date)}`;
  if (d === 0) return 'Today';
  if (d === 1) return 'Tomorrow';
  return fmtDay(t.due_date);
}

/** Urgent first, then the earliest due date, then the oldest. */
export const byUrgency = (a: TodoItem, b: TodoItem) =>
  Number(b.is_urgent) - Number(a.is_urgent) || (a.due_date ?? '9999').localeCompare(b.due_date ?? '9999') || a.created_ms - b.created_ms;
