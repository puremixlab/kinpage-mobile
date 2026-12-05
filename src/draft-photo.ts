import { ImageManipulator, SaveFormat } from 'expo-image-manipulator';
import { launchImageLibraryAsync } from 'expo-image-picker';
import { MobileError } from './network';

const maxPhotoBytes = 512 * 1024;

export async function chooseDraftPhoto(): Promise<string | null> {
  const result = await launchImageLibraryAsync({ mediaTypes: ['images'] });
  if (result.canceled) return null;
  const asset = result.assets[0];
  for (const [maxEdge, compress] of [[1600, 0.78], [1152, 0.72], [800, 0.66]] as const) {
    const context = ImageManipulator.manipulate(asset.uri);
    const maxDimension = Math.max(asset.width, asset.height);
    if (maxDimension > maxEdge) {
      context.resize(asset.width >= asset.height ? { width: maxEdge, height: null } : { width: null, height: maxEdge });
    }
    const rendered = await context.renderAsync();
    const { base64 } = await rendered.saveAsync({ base64: true, compress, format: SaveFormat.JPEG });
    if (!base64) throw new MobileError('photo_unavailable');
    const padding = base64.endsWith('==') ? 2 : base64.endsWith('=') ? 1 : 0;
    if (base64.length * 3 / 4 - padding <= maxPhotoBytes) return base64;
  }
  throw new MobileError('photo_too_large');
}
