import { describe, expect, it } from 'vitest';
import { escapeHtml } from '../src/html';

describe('a name in an HTML text', () => {
  it('has no tag, attribute quote or entity of its own', () => {
    expect(escapeHtml('a<img src=x onerror="alert(1)">&\'')).toBe('a&lt;img src=x onerror=&quot;alert(1)&quot;&gt;&amp;&#39;');
  });

  it('stays as it is when it has none of these characters', () => {
    expect(escapeHtml('com.example.Outer$Inner')).toBe('com.example.Outer$Inner');
  });
});
