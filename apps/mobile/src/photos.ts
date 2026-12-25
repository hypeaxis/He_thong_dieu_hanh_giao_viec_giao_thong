// Chụp/chọn, nén và PUT ảnh bằng chứng (M04). Logic thuần nằm ở evidence.ts để test bằng node.
import * as Crypto from 'expo-crypto';
import { Directory, Paths } from 'expo-file-system';
import { ImageManipulator, SaveFormat } from 'expo-image-manipulator';
import * as ImagePicker from 'expo-image-picker';
import { putImage, type UploadSlot } from '@wo/shared';
import { DATA_MODE } from './config';
import { fitPixels, MAX_IMAGE_BYTES, type Photo } from './evidence';

const blobOf = async (uri: string) => (await fetch(uri)).blob();

/** Chuyển về JPEG, thu nhỏ nếu quá 20 triệu pixel, nén thêm nếu còn quá 5 MB; đo lại byte sau khi xử lý */
async function prepare(asset: ImagePicker.ImagePickerAsset): Promise<Photo> {
  const ctx = ImageManipulator.manipulate(asset.uri);
  const fit = fitPixels(asset.width, asset.height);
  if (asset.width > 0 && fit.width !== asset.width) ctx.resize({ width: fit.width });
  const img = await ctx.renderAsync();
  let out = await img.saveAsync({ format: SaveFormat.JPEG, compress: 0.8 });
  let size = (await blobOf(out.uri)).size;
  for (const compress of [0.6, 0.4]) {
    if (size <= MAX_IMAGE_BYTES) break;
    out = await img.saveAsync({ format: SaveFormat.JPEG, compress });
    size = (await blobOf(out.uri)).size;
  }
  return { id: Crypto.randomUUID(), uri: out.uri, contentType: 'image/jpeg', sizeBytes: size, width: out.width, height: out.height, status: 'ready' };
}

/** null khi người dùng hủy; ném lỗi 'camera-denied' khi không cho quyền camera */
export async function pickPhotos(source: 'camera' | 'library', remaining: number): Promise<Photo[] | null> {
  let res: ImagePicker.ImagePickerResult;
  if (source === 'camera') {
    // Hỏi quyền lúc dùng; từ chối vẫn cho nhập chữ (M04)
    if (!(await ImagePicker.requestCameraPermissionsAsync()).granted) throw new Error('camera-denied');
    res = await ImagePicker.launchCameraAsync({ mediaTypes: ['images'], quality: 1 });
  } else {
    // Android 13+ dùng bộ chọn ảnh của hệ thống, không cần quyền thư viện
    res = await ImagePicker.launchImageLibraryAsync({ mediaTypes: ['images'], allowsMultipleSelection: true, selectionLimit: remaining, quality: 1 });
  }
  if (res.canceled) return null;
  const out: Photo[] = [];
  for (const a of res.assets.slice(0, remaining)) out.push(await prepare(a));
  return out;
}

/** Xóa ảnh của phiên cũ trên máy (M02 bước 3): ảnh chụp/chọn, bản nén, bản lưu của ảnh đã xem (thư mục của Fresco) */
export function clearPhotoFiles() {
  for (const name of ['ImagePicker', 'ImageManipulator', 'image_cache']) {
    try {
      const dir = new Directory(Paths.cache, name);
      if (dir.exists) dir.delete();
    } catch {
      // không chặn đăng xuất; lần đăng nhập sau xóa lại
    }
  }
}

/** PUT nhị phân thẳng lên link T09 (không JWT, không multipart) */
export async function putPhoto(slot: UploadSlot, photo: Photo): Promise<void> {
  // shortcut: dữ liệu mẫu trả putUrl giả (fixture.invalid), coi như PUT thành công; ảnh thật cần MinIO của backend
  if (DATA_MODE === 'FIXTURE') return new Promise((r) => setTimeout(r, 400));
  await putImage(slot, await blobOf(photo.uri));
}
