/** Soft coloured light behind the page; without it the glass would have nothing to blur. */
export function AmbientBackground() {
  return (
    <div aria-hidden="true" className="pointer-events-none fixed inset-0 -z-10 overflow-hidden">
      <div className="absolute -top-32 -left-24 size-96 rounded-full bg-accent/40 blur-3xl dark:bg-accent/25" />
      <div className="absolute top-1/3 -right-32 size-[28rem] rounded-full bg-[#8a5a3c]/30 blur-3xl dark:bg-[#8a5a3c]/50" />
      <div className="absolute -bottom-40 left-1/4 size-96 rounded-full bg-cream/70 blur-3xl dark:bg-accent/15" />
    </div>
  );
}