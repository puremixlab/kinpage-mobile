import { useIsFocused } from '@react-navigation/native';
import type { NativeStackScreenProps } from '@react-navigation/native-stack';
import { CameraView, useCameraPermissions } from 'expo-camera';
import { Check, Link2, Monitor, QrCode, Trash2 } from 'lucide-react-native';
import { useCallback, useRef, useState } from 'react';
import { Alert, Keyboard, Linking, Platform, Pressable, StyleSheet, Text, View } from 'react-native';
import { forgetConnection, listConnections, savePairedDesktop, selectConnection } from './connection-storage';
import { copy, errorMessage } from './copy';
import { connectionLabel, listDesktopSites, type Connection } from './desktop';
import { MobileError } from './network';
import { isDesktopOffline, usePublicationRefresh } from './publication-refresh';
import { getPublishWorkspace } from './publish-tasks';
import { parsePairingLink, type PairingOffer } from './remote-pairing';
import type { Routes } from './routes';
import { usePalette } from './theme';
import { Button, Field, IconButton, layout, Loading, Notice, Page, Screen } from './ui';

type Availability = 'checking' | 'online' | 'offline' | 'revoked' | 'unavailable';
type SavedDesktop = Awaited<ReturnType<typeof listConnections>>[number] & { status: Availability };

async function desktopStatus(connection: Connection): Promise<Availability> {
  try {
    if (!await getPublishWorkspace(connection)) await listDesktopSites(connection);
    return 'online';
  } catch (cause) {
    if (isDesktopOffline(cause)) return 'offline';
    if (cause instanceof MobileError && cause.code === 'pairing_revoked') return 'revoked';
    return 'unavailable';
  }
}

export function DesktopScreen({ navigation }: NativeStackScreenProps<Routes, 'Desktop'>) {
  const { colors } = usePalette();
  const [desktops, setDesktops] = useState<SavedDesktop[]>([]);
  const [loading, setLoading] = useState(true);
  const [working, setWorking] = useState(false);
  const [error, setError] = useState('');
  const refresh = usePublicationRefresh(useCallback(async (visible) => {
    try {
      const saved = await listConnections();
      if (!visible()) return false;
      setDesktops((before) => saved.map((item) => ({
        ...item, status: before.find((row) => row.key === item.key)?.status ?? 'checking',
      })));
      setLoading(false);
      await Promise.all(saved.map(async (item) => {
        const status = await desktopStatus(item.connection);
        if (visible()) setDesktops((before) => before.map((row) => row.key === item.key ? { ...row, status } : row));
      }));
      return saved.length > 0;
    } catch (cause) {
      if (visible()) {
        setError(errorMessage(cause));
        setLoading(false);
      }
      return false;
    }
  }, []));

  async function update(key: string, remove: boolean) {
    setWorking(true);
    setError('');
    try {
      if (remove) {
        await forgetConnection(key);
        setDesktops((before) => before.filter((row) => row.key !== key));
      } else {
        await selectConnection(key);
        setDesktops((before) => before.map((row) => ({ ...row, active: row.key === key })));
      }
      refresh();
    } catch (cause) {
      setError(errorMessage(cause));
    } finally {
      setWorking(false);
    }
  }

  return <Screen><Page>
    <Button label={copy.pairDesktop} icon={QrCode} onPress={() => navigation.navigate('PairDesktop')} />
    {loading && <Loading />}
    {!loading && !desktops.length && <Text style={[layout.body, { color: colors.muted }]}>{copy.noPairedDesktops}</Text>}
    {error && <Notice text={error} error />}
    {desktops.map(({ key, active, connection, status }) => <View key={key} style={[
      layout.row, styles.desktop, { backgroundColor: active ? colors.soft : colors.paper, borderColor: colors.line },
    ]}>
      <Pressable accessibilityRole="button" accessibilityState={{ selected: active }} disabled={working || active}
        onPress={() => void update(key, false)} style={[layout.row, styles.selectDesktop]}>
        <Monitor color={colors.accent} size={20} accessible={false} />
        <View style={{ flex: 1 }}>
          <Text numberOfLines={2} style={[layout.label, { color: colors.text }]}>{connectionLabel(connection)}</Text>
          <Text style={[layout.small, { color: status === 'revoked' ? colors.danger : colors.muted }]}>
            {copy.desktopAvailability[status]}{active ? ' · ' + copy.activeDesktop : ''}
          </Text>
        </View>
        {active && <Check color={colors.accent} size={18} accessible={false} />}
      </Pressable>
      <IconButton label={copy.forgetConnection + ' · ' + connectionLabel(connection)} icon={Trash2} disabled={working}
        onPress={() => Alert.alert(copy.forgetConnection, copy.forgetBody, [
          { text: copy.cancel, style: 'cancel' },
          { text: copy.remove, style: 'destructive', onPress: () => void update(key, true) },
        ])} />
    </View>)}
    <Button label={copy.directDesktop} icon={Link2} tone="quiet" onPress={() => navigation.navigate('DirectDesktop')} />
  </Page></Screen>;
}

export function PairDesktopScreen({ navigation }: NativeStackScreenProps<Routes, 'PairDesktop'>) {
  const { colors } = usePalette();
  const focused = useIsFocused();
  const [permission, requestPermission] = useCameraPermissions();
  const [scanning, setScanning] = useState(false);
  const [link, setLink] = useState('');
  const [name, setName] = useState(Platform.OS === 'ios' ? 'iPhone' : 'Android');
  const [offer, setOffer] = useState<PairingOffer | null>(null);
  const [error, setError] = useState('');
  const [working, setWorking] = useState(false);
  const capture = useRef(false);
  const submitting = useRef(false);

  function receiveLink(value: string) {
    Keyboard.dismiss();
    setScanning(false);
    try {
      setOffer(parsePairingLink(value));
      setError('');
    } catch (cause) {
      setError(errorMessage(cause));
    }
  }

  async function scan() {
    setError('');
    try {
      const result = permission?.granted ? permission : await requestPermission();
      if (result.granted) {
        capture.current = false;
        setScanning(true);
      } else if (!result.canAskAgain) {
        setError(copy.cameraPermission);
      }
    } catch {
      setError(copy.cameraPermission);
    }
  }

  async function confirm() {
    if (!offer || submitting.current) return;
    submitting.current = true;
    setWorking(true);
    setError('');
    Keyboard.dismiss();
    try {
      await savePairedDesktop(offer, name);
      if (navigation.isFocused()) navigation.goBack();
    } catch (cause) {
      setError(errorMessage(cause));
    } finally {
      submitting.current = false;
      setWorking(false);
    }
  }

  return <Screen><Page>
    {!offer && <>
      <Text style={[layout.body, { color: colors.muted }]}>{copy.pairingHint}</Text>
      {scanning && focused ? <>
        <View style={styles.camera}>
          <CameraView style={StyleSheet.absoluteFill} barcodeScannerSettings={{ barcodeTypes: ['qr'] }}
            onMountError={() => { setScanning(false); setError(copy.cameraPermission); }}
            onBarcodeScanned={({ data }) => {
              if (capture.current) return;
              capture.current = true;
              receiveLink(data);
            }} />
        </View>
        <Button label={copy.cancel} tone="quiet" onPress={() => setScanning(false)} />
      </> : <Button label={copy.scanPairing} icon={QrCode} onPress={() => void scan()} />}
      {permission && !permission.canAskAgain && !permission.granted &&
        <Button label={copy.openPhoneSettings} tone="quiet" onPress={() => void Linking.openSettings().catch(() => setError(copy.cameraPermission))} />}
      <Field label={copy.pairingLink} value={link} onChangeText={setLink} maxLength={1024} autoCapitalize="none"
        autoCorrect={false} keyboardType="url" secureTextEntry />
      <Button label={copy.usePairingLink} icon={Link2} tone="quiet" disabled={!link.trim()} onPress={() => receiveLink(link)} />
    </>}
    {offer && <>
      <Notice text={copy.pairingRelay + ' · ' + new URL(offer.origin).host} />
      <Field label={copy.phoneName} value={name} onChangeText={setName} maxLength={40} editable={!working} />
      <Button label={copy.confirmPairing} icon={Check} busy={working} disabled={!name.trim()} onPress={() => void confirm()} />
      <Button label={copy.cancel} tone="quiet" disabled={working} onPress={() => { setOffer(null); setError(''); setLink(''); }} />
    </>}
    {error && <Notice text={error} error />}
  </Page></Screen>;
}

const styles = StyleSheet.create({
  desktop: { borderWidth: 1, borderRadius: 14, paddingLeft: 12, paddingRight: 4, gap: 4 },
  selectDesktop: { flex: 1, minHeight: 58, paddingVertical: 8 },
  camera: { width: '100%', aspectRatio: 1, overflow: 'hidden', borderRadius: 14, backgroundColor: '#101410' },
});
