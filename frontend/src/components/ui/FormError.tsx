export function FormError({ message }: { message: string }) {
  return (
    <p role="alert" className="rounded-xl bg-red-500/15 px-3 py-2 text-sm font-medium text-red-800 dark:text-red-200">
      {message}
    </p>
  );
}