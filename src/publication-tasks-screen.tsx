import type { NativeStackScreenProps } from '@react-navigation/native-stack';
import { useSQLiteContext } from 'expo-sqlite';
import { ArrowUpRight, ClipboardList, Monitor, RefreshCw } from 'lucide-react-native';
import { useCallback, useState } from 'react';
import { FlatList, Pressable, StyleSheet, Text, View } from 'react-native';
import { getConnection } from './connection-storage';
import { copy, errorMessage } from './copy';
import { connectionIdentity } from './desktop';
import { MobileError } from './network';
import {
  getLocalPublication, type LocalPublication, listLocalPublications, rememberSharedTask, resumeSharedPublication,
} from './publication-queue';
import { canRetryPublicationRead, isDesktopOffline, usePublicationRefresh } from './publication-refresh';
import { type PublishTask, getPublishWorkspace, listPublishTasks } from './publish-tasks';
import type { Routes } from './routes';
import { serif, usePalette } from './theme';
import { Button, EmptyState, layout, Loading, Notice, Screen } from './ui';

type TaskList = { desktopOrigin: string; desktopId: string; tasks: PublishTask[] };
type TaskRow = {
  key: string;
  title: string;
  siteName: string;
  status: string;
  updatedAt: number;
  destination: Routes['PublicationTask'];
};
type DesktopState = 'loading' | 'unconfigured' | 'legacy' | 'online' | 'offline' | 'error';

function publicationRows(local: LocalPublication[], remote: TaskList | null, offline: boolean): TaskRow[] {
  const rows = local.map((item) => ({
    key: item.draftId, title: item.title, siteName: item.siteName,
    updatedAt: item.task?.updatedAt ?? item.updatedAt, destination: { draftId: item.draftId },
    status: item.task ? copy.taskStatus[item.task.status]
      : item.blockedCode ? copy.taskNeedsReview : offline ? copy.awaitingDesktop : copy.awaitingReceipt,
  }));
  if (!remote) return rows.sort((left, right) => right.updatedAt - left.updatedAt);
  const localIds = new Set(local.filter((item) => item.desktopId === remote.desktopId).map((item) => item.task?.taskId));
  const remoteRows = remote.tasks.filter((task) => !localIds.has(task.taskId)).map((task) => ({
    key: 'remote/' + task.taskId, title: task.title, siteName: task.siteName, updatedAt: task.updatedAt,
    status: copy.taskStatus[task.status], destination: { desktopOrigin: remote.desktopOrigin, task },
  }));
  return [...rows, ...remoteRows].sort((left, right) => right.updatedAt - left.updatedAt);
}

export function PublicationTasksScreen({ navigation }: NativeStackScreenProps<Routes, 'PublicationTasks'>) {
  const db = useSQLiteContext();
  const { colors } = usePalette();
  const [local, setLocal] = useState(() => listLocalPublications(db));
  const [remote, setRemote] = useState<TaskList | null>(null);
  const [desktop, setDesktop] = useState<DesktopState>('loading');
  const [error, setError] = useState('');

  const refresh = usePublicationRefresh(useCallback(async (visible) => {
    try {
      setLocal(listLocalPublications(db));
      const connection = await getConnection();
      if (!visible()) return false;
      if (!connection) {
        setDesktop('unconfigured');
        setRemote(null);
        setError('');
        return false;
      }
      const origin = connectionIdentity(connection);
      setRemote((previous) => previous?.desktopOrigin === origin ? previous : null);
      const workspace = await getPublishWorkspace(connection);
      if (!visible()) return false;
      if (!workspace) {
        setDesktop('legacy');
        setRemote(null);
        setError('');
        return false;
      }
      const { desktopId } = workspace;
      setRemote((previous) => previous?.desktopId === desktopId ? previous : null);
      const matching = () => listLocalPublications(db)
        .filter((item) => item.desktopOrigin === origin && item.desktopId === desktopId);
      const tasks = await listPublishTasks(connection, desktopId);
      if (!visible()) return false;
      const byId = new Map(tasks.map((task) => [task.taskId, task]));
      setRemote({ desktopOrigin: origin, desktopId, tasks });
      setDesktop('online');
      setError('');
      for (const item of matching()) {
        if (!visible()) return false;
        if (item.task) {
          const latest = byId.get(item.task.taskId);
          if (latest && latest.version > item.task.version) rememberSharedTask(db, item, latest);
        } else if (!item.blockedCode) {
          try {
            await resumeSharedPublication(db, connection, item.draftId);
          } catch (cause) {
            if (!getLocalPublication(db, item.draftId)?.blockedCode) throw cause;
          }
        }
        if (visible()) setLocal(listLocalPublications(db));
      }
      return true;
    } catch (cause) {
      if (visible()) {
        if (cause instanceof MobileError &&
          (cause.code === 'auth_required' || cause.code === 'auth_disabled' || cause.code === 'desktop_mismatch' ||
            cause.code === 'pairing_revoked')) setRemote(null);
        setDesktop(isDesktopOffline(cause) ? 'offline' : 'error');
        setError(isDesktopOffline(cause) ? '' : errorMessage(cause));
      }
      return canRetryPublicationRead(cause);
    }
  }, [db]));

  const rows = publicationRows(local, remote, desktop === 'offline' || desktop === 'unconfigured');
  return <Screen>
    <FlatList data={rows} keyExtractor={(row) => row.key} contentContainerStyle={[layout.page, styles.list]}
      ListHeaderComponent={<View style={layout.stack}>
        {desktop === 'loading' && <Loading />}
        {desktop === 'unconfigured' && <>
          <Notice text={copy.connectForTasks} />
          <Button label={copy.configureDesktop} icon={Monitor} tone="quiet" onPress={() => navigation.navigate('Desktop')} />
        </>}
        {desktop === 'legacy' && <Notice text={copy.upgradeForTasks} />}
        {desktop === 'offline' && <Notice text={copy.desktopOffline} />}
        {desktop === 'online' && <Notice text={copy.desktopOnline} />}
        {!!error && <Notice text={error} error />}
        {(desktop === 'online' || desktop === 'offline' || desktop === 'error') &&
          <Button label={copy.refreshTasks} icon={RefreshCw} tone="quiet" onPress={refresh} />}
      </View>}
      ListEmptyComponent={desktop === 'online'
        ? <EmptyState icon={ClipboardList} title={copy.noTasks} body={copy.noTasksBody} /> : undefined}
      renderItem={({ item }) => <Pressable accessibilityRole="button" onPress={() => navigation.navigate('PublicationTask', item.destination)}
        style={({ pressed }) => [layout.row, styles.card, {
          backgroundColor: pressed ? colors.soft : colors.paper, borderColor: colors.line,
        }]}>
        <View style={layout.flex}>
          <Text style={[layout.small, { color: colors.accent }]} numberOfLines={2}>{item.status} · {item.siteName}</Text>
          <Text style={[styles.title, { color: colors.text }]} numberOfLines={2}>{item.title.trim() || item.siteName}</Text>
        </View>
        <ArrowUpRight size={18} color={colors.muted} accessible={false} />
      </Pressable>} />
  </Screen>;
}

const styles = StyleSheet.create({
  list: { paddingTop: 20, gap: 12 },
  card: { borderWidth: 1, borderRadius: 11, padding: 16, marginTop: 4 },
  title: { fontFamily: serif, fontSize: 23, fontWeight: '600', marginTop: 4 },
});
