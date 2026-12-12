import { Component, ElementRef, Input, OnChanges, ViewChild } from '@angular/core';
import mermaid from 'mermaid';

let initialised = false;
let counter = 0;

/** Renders a Mermaid diagram (sanitised by Mermaid's strict security level). */
@Component({
  selector: 'app-mermaid',
  standalone: true,
  template: `
    <div class="diagram" #host></div>
    @if (error) {
      <p class="error small">Diagramme invalide : {{ error }}</p>
      <pre class="code">{{ source }}</pre>
    }
  `
})
export class MermaidViewComponent implements OnChanges {
  @Input() source: string | null = null;
  @ViewChild('host', { static: true }) host!: ElementRef<HTMLDivElement>;
  error: string | null = null;

  async ngOnChanges(): Promise<void> {
    if (!initialised) {
      mermaid.initialize({ startOnLoad: false, securityLevel: 'strict', theme: 'neutral' });
      initialised = true;
    }
    this.error = null;
    this.host.nativeElement.textContent = '';
    if (!this.source) {
      return;
    }
    try {
      const { svg } = await mermaid.render(`mmd-${++counter}`, this.source);
      this.host.nativeElement.innerHTML = svg;
    } catch (e) {
      this.error = e instanceof Error ? e.message.split('\n')[0] : 'erreur de rendu';
    }
  }
}
