import { useEffect, useState, type ComponentProps } from 'react';
import { Input } from './Input';

interface DebouncedInputProps extends Omit<ComponentProps<'input'>, 'value' | 'onChange'> {
  /** What the outside world (the address bar) currently holds. */
  value: string;
  /** Called once the typing has paused. */
  onCommit: (value: string) => void;
  delay?: number;
  /** Cleans every typed value, for example digits only. */
  normalize?: (value: string) => string;
}

/** A text field that reports its value only after a pause, and follows the outside value when that changes. */
export function DebouncedInput({ value, onCommit, delay = 350, normalize, ...props }: DebouncedInputProps) {
  const [text, setText] = useState(value);
  const [seen, setSeen] = useState(value);

  // the outside value changed (Back button, "Clear filters"): show it
  if (value !== seen) {
    setSeen(value);
    setText(value);
  }

  useEffect(() => {
    if (text === value) {
      return;
    }
    const timer = setTimeout(() => onCommit(text), delay);
    return () => clearTimeout(timer);
  }, [text, value, delay, onCommit]);

  return (
    <Input
      value={text}
      onChange={(event) => setText(normalize ? normalize(event.target.value) : event.target.value)}
      {...props}
    />
  );
}