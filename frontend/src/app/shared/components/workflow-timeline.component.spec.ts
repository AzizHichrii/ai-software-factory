import { WorkflowTimelineComponent } from './workflow-timeline.component';
import { AgentExecution } from '../models/api.models';

describe('WorkflowTimelineComponent', () => {
  const exec = (agentType: AgentExecution['agentType'], status: string): AgentExecution => ({
    id: agentType + status, workflowId: 'w', agentType, status, inputSummary: null, outputSummary: null, warnings: null,
    errorMessage: null, modelName: null, promptVersion: null, tokensInput: null, tokensOutput: null, durationMs: null,
    attempt: 1, startedAt: '', completedAt: null
  });

  it('derives the state of each step from its last execution', () => {
    const c = new WorkflowTimelineComponent();
    c.executions = [exec('REQUIREMENTS', 'COMPLETED'), exec('ARCHITECTURE', 'WAITING_FOR_APPROVAL'), exec('TESTING', 'FAILED')];
    expect(c.state('REQUIREMENTS')).toBe('done');
    expect(c.state('ARCHITECTURE')).toBe('waiting');
    expect(c.state('TESTING')).toBe('failed');
    expect(c.state('REVIEW')).toBe('todo');
  });
});
