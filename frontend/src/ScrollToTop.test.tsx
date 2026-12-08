import { fireEvent, render, screen } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import ScrollToTop from './ScrollToTop';

describe('ScrollToTop', () => {
  const originalScrollTo = window.scrollTo;

  afterEach(() => {
    vi.restoreAllMocks();
    Object.defineProperty(window, 'scrollTo', { value: originalScrollTo, writable: true });
    Object.defineProperty(window, 'scrollY', { value: 0, writable: true });
  });

  it('appears after scrolling and returns to the top when clicked', () => {
    const scrollTo = vi.fn();
    Object.defineProperty(window, 'scrollTo', { value: scrollTo, writable: true });
    Object.defineProperty(window, 'scrollY', { value: 900, writable: true });

    render(<ScrollToTop />);
    fireEvent.scroll(window);

    const button = screen.getByRole('button', { name: /back to top/i });
    expect(button).toHaveClass('visible');

    fireEvent.click(button);
    expect(scrollTo).toHaveBeenCalledWith({ top: 0, left: 0, behavior: 'smooth' });
  });
});
