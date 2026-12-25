import type { LucideIcon } from 'lucide-react';

/** A small heading with a rule that splits a two-column form into parts. */
export function FormSection({ icon: Icon, title }: { icon: LucideIcon; title: string }) {
  return (
    <div className="flex items-center gap-2 md:col-span-2">
      <Icon className="size-4 text-muted" aria-hidden="true" />
      <h2 className="text-xs font-semibold tracking-wider text-muted uppercase">{title}</h2>
      <div className="h-px flex-1 bg-line" aria-hidden="true" />
    </div>
  );
}