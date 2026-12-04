import type { EntryKey } from './storage';
import type { PublishTask } from './publish-tasks';

export type Routes = {
  Home: undefined;
  Draft: { id: string };
  Publish: { id: string };
  PublicationTasks: undefined;
  PublicationTask: { draftId: string } | { desktopOrigin: string; task: PublishTask };
  Article: EntryKey;
  Subscribe: undefined;
  Subscriptions: undefined;
  Desktop: undefined;
};

export type Tabs = { Writing: undefined; Reading: undefined; Settings: undefined };
