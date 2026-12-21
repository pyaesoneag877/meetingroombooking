import { clsx, type ClassValue } from 'clsx';
import { twMerge } from 'tailwind-merge';

/** Joins class names and lets the last Tailwind class win when two of them conflict. */
export function cn(...inputs: ClassValue[]): string {
  return twMerge(clsx(inputs));
}