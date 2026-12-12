import { Component, Input } from '@angular/core';
import { AgentExecution, AgentType, Workflow } from '../models/api.models';

export const STEPS: { type: AgentType; label: string }[] = [
  { type: 'REQUIREMENTS', label: 'Exigences' },
  { type: 'ARCHITECTURE', label: 'Architecture' },
  { type: 'DATABASE', label: 'Données' },
  { type: 'CODE_GENERATION', label: 'Code' },
  { type: 'TESTING', label: 'Tests' },
  { type: 'REVIEW', label: 'Revue' }
];

/** Progress of the workflow: one dot per agent, coloured by the last execution of that agent. */
@Component({
  selector: 'app-timeline',
  standalone: true,
  template: `
    <ol class="timeline">
      @for (step of steps; track step.type) {
        <li [class]="state(step.type)">
          <span class="dot"></span>
          <span>{{ step.label }}</span>
        </li>
      }
    </ol>
  `
})
export class WorkflowTimelineComponent {
  @Input() workflow: Workflow | null = null;
  @Input() executions: AgentExecution[] = [];
  readonly steps = STEPS;

  state(type: AgentType): string {
    const runs = this.executions.filter((e) => e.agentType === type || (type === 'TESTING' && e.agentType === 'CORRECTION'));
    const last = runs[runs.length - 1];
    if (!last) return 'todo';
    if (last.status === 'RUNNING') return 'running';
    if (last.status === 'FAILED') return 'failed';
    if (last.status === 'WAITING_FOR_APPROVAL') return 'waiting';
    return 'done';
  }
}
