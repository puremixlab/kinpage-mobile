import type { NativeStackScreenProps } from '@react-navigation/native-stack';
import { useSQLiteContext } from 'expo-sqlite';
import { ArrowUpRight, Monitor, RefreshCw, Share2 } from 'lucide-react-native';
import { useCallback, useState } from 'react';
import { Alert, Share, Text, View } from 'react-native';
import { getConnection } from './connection-storage';
import { copy, errorMessage, formatDate } from './copy';
import { connectionIdentity } from './desktop';
import { openLink } from './markdown';
import { MobileError } from './network';
import { getLocalPublication, resumeSharedPublication } from './publication-queue';
import { canRetryPublicationRead, isDesktopOffline, usePublicationRefresh } from './publication-refresh';
import { getPublishTask, isFinishedTask } from './publish-tasks';
import type { Routes } from './routes';
import { usePalette } from './theme';
import { Button, layout, Notice, Page, Screen } from './ui';

type LoadIssue = { text: string; offline?: boolean; configure?: boolean };

export function PublicationTaskScreen({ navigation, route }: NativeStackScreenProps<Routes, 'PublicationTask'>) {
  const db = useSQLiteContext();
  const { colors } = usePalette();
  const draftId = 'draftId' in route.params ? route.params.draftId : null;
  const remote = 'task' in route.params ? route.params : null;
  const [local, setLocal] = useState(() => draftId ? getLocalPublication(db, draftId) : null);
  const [remoteTask, setRemoteTask] = useState(remote?.task ?? null);
  const [issue, setIssue] = useState<LoadIssue | null>(null);
  const task = draftId ? local?.task : remoteTask;

  const refresh = usePublicationRefresh(useCallback(async (visible) => {
    try {
      const current = draftId ? getLocalPublication(db, draftId) : null;
      if (draftId) setLocal(current);
      if (draftId && (!current || current.blockedCode || isFinishedTask(current.task))) {
        setIssue(null);
        return false;
      }
      const connection = await getConnection();
      if (!visible()) return false;
      if (!connection) {
        setIssue({ text: copy.connectForTasks, configure: true });
        return false;
      }
      if (current) {
        const updated = await resumeSharedPublication(db, connection, current.draftId);
        if (visible()) {
          setLocal(updated);
          setIssue(null);
        }
        return !!updated && !updated.blockedCode && !isFinishedTask(updated.task);
      }
      if (!remote) return false;
      if (connectionIdentity(connection) !== remote.desktopOrigin) throw new MobileError('desktop_mismatch');
      const updated = await getPublishTask(connection, remote.task.desktopId, remote.task.taskId);
      if (visible()) {
        setRemoteTask((previous) => previous && previous.version >= updated.version ? previous : updated);
        setIssue(null);
      }
      return !isFinishedTask(updated);
    } catch (cause) {
      if (visible()) {
        if (draftId) setLocal(getLocalPublication(db, draftId));
        if (isDesktopOffline(cause)) setIssue({ text: copy.desktopOffline, offline: true });
        else {
          const configure = cause instanceof MobileError &&
            (cause.code === 'auth_required' || cause.code === 'auth_disabled' || cause.code === 'desktop_mismatch' ||
              cause.code === 'pairing_revoked');
          setIssue({ text: errorMessage(cause), configure });
        }
      }
      return canRetryPublicationRead(cause);
    }
  }, [db, draftId, remote]));

  if (!local && !task) return <Screen><Page><Notice text={copy.noArticle} error /></Page></Screen>;
  const blocked = local?.blockedCode;
  const status = blocked ? copy.taskNeedsReview : task ? copy.taskStatus[task.status]
    : issue?.offline || issue?.configure ? copy.awaitingDesktop : copy.awaitingReceipt;
  const completed = task?.status === 'completed' ? task.result : undefined;
  const link = completed?.articleUrl;
  const title = task?.title || local?.title || copy.untitled;

  return <Screen><Page>
    <View style={{ gap: 6 }}>
      <Text accessibilityRole="header" style={[layout.headline, { color: colors.text }]}>{title}</Text>
      <Text style={[layout.small, { color: colors.muted }]}>{task?.siteName ?? local?.siteName} · {copy.taskSource[task?.source ?? 'mobile']}</Text>
    </View>
    <Notice text={status} error={!!blocked || task?.status === 'failed'} />
    {task && <Text selectable style={[layout.small, { color: colors.muted }]}>{copy.taskId} · {task.taskId}</Text>}
    {task?.failure && <Notice text={task.failure.message || task.failure.code} error />}
    {blocked && <Notice text={errorMessage(new MobileError(blocked))} error />}
    {blocked && draftId && <Button label={copy.reviewDraft} tone="quiet"
      onPress={() => navigation.navigate('Draft', { id: draftId })} />}
    {!blocked && issue && <Notice text={issue.text} error={!issue.offline && !issue.configure} />}
    {completed?.hosted && <View style={{ gap: 4 }}>
      <Text style={[layout.label, { color: colors.accent }]}>{copy.taskHosted}</Text>
      <Text style={[layout.small, { color: colors.muted }]}>{copy.taskVerifiedAt} · {formatDate(completed.hosted.verifiedAt)}</Text>
    </View>}
    {link && <>
      <Button label={copy.openArticle} icon={ArrowUpRight} onPress={() => openLink(link)} />
      <Button label={copy.shareLink} icon={Share2} tone="quiet"
        onPress={() => { void Share.share({ message: link }).catch((cause) => Alert.alert(errorMessage(cause))); }} />
    </>}
    {!blocked && !isFinishedTask(task) && <>
      {issue?.configure
        ? <Button label={copy.configureDesktop} icon={Monitor} tone="quiet" onPress={() => navigation.navigate('Desktop')} />
        : <Button label={copy.refreshTasks} icon={RefreshCw} tone="quiet" onPress={refresh} />}
    </>}
  </Page></Screen>;
}
