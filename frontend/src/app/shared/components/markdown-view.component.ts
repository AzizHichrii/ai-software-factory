import { Component, Input, OnChanges } from '@angular/core';
import { marked } from 'marked';
import { MermaidViewComponent } from './mermaid-view.component';

interface Part {
  kind: 'md' | 'mermaid';
  value: string;
}

/** Markdown rendering (Angular sanitises the HTML) with ```mermaid blocks drawn as diagrams. */
@Component({
  selector: 'app-markdown',
  standalone: true,
  imports: [MermaidViewComponent],
  template: `
    <div class="markdown">
      @for (part of parts; track $index) {
        @if (part.kind === 'md') {
          <div [innerHTML]="part.value"></div>
        } @else {
          <app-mermaid [source]="part.value" />
        }
      }
    </div>
  `
})
export class MarkdownViewComponent implements OnChanges {
  @Input() text: string | null = null;
  parts: Part[] = [];

  ngOnChanges(): void {
    const source = this.text ?? '';
    const parts: Part[] = [];
    const regex = /```mermaid\s*\n([\s\S]*?)```/g;
    let last = 0;
    let match: RegExpExecArray | null;
    while ((match = regex.exec(source)) !== null) {
      parts.push({ kind: 'md', value: this.render(source.slice(last, match.index)) });
      parts.push({ kind: 'mermaid', value: match[1].trim() });
      last = match.index + match[0].length;
    }
    parts.push({ kind: 'md', value: this.render(source.slice(last)) });
    this.parts = parts;
  }

  private render(md: string): string {
    return marked.parse(md, { async: false, gfm: true }) as string;
  }
}
