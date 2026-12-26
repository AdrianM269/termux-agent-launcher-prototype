package com.termux.multisplit;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Reads package metadata straight from the binary AndroidManifest.xml inside an APK.
 *
 * PackageManager.getPackageArchiveInfo() rejects split APKs ("Expected base APK, but found
 * split"), so the manifest is parsed directly instead of relying on that API.
 */
public final class ApkManifest {

    public static final class Info {
        public final String packageName;
        public final long versionCode;
        public final String versionName;
        /** Feature split name, or null for a base APK. */
        public final String splitName;
        /** {@code <uses-permission>} names declared in this APK's manifest, in order. */
        public final List<String> permissions;

        public Info(String packageName, long versionCode, String versionName, String splitName) {
            this(packageName, versionCode, versionName, splitName, Collections.emptyList());
        }

        public Info(String packageName, long versionCode, String versionName, String splitName,
                    List<String> permissions) {
            this.packageName = packageName;
            this.versionCode = versionCode;
            this.versionName = versionName;
            this.splitName = splitName == null || splitName.isEmpty() ? null : splitName;
            this.permissions = permissions == null || permissions.isEmpty()
                ? Collections.emptyList()
                : Collections.unmodifiableList(new ArrayList<>(permissions));
        }
    }

    private static final int RES_STRING_POOL_TYPE = 0x0001;
    private static final int RES_XML_TYPE = 0x0003;
    private static final int RES_XML_RESOURCE_MAP_TYPE = 0x0180;
    private static final int RES_XML_START_ELEMENT_TYPE = 0x0102;

    private static final int TYPE_STRING = 0x03;
    private static final int TYPE_INT_DEC = 0x10;
    private static final int TYPE_INT_HEX = 0x11;

    private static final int ATTR_NAME = 0x01010003;
    private static final int ATTR_VERSION_CODE = 0x0101021b;
    private static final int ATTR_VERSION_NAME = 0x0101021c;
    private static final String ANDROID_NAMESPACE = "http://schemas.android.com/apk/res/android";
    private static final int NO_INDEX = -1;
    private static final int MAX_MANIFEST_BYTES = 4 * 1024 * 1024;

    private ApkManifest() {
    }

    public static Info read(File apk) throws IOException {
        try (ZipFile zip = new ZipFile(apk)) {
            ZipEntry entry = zip.getEntry("AndroidManifest.xml");
            if (entry == null) {
                throw new IOException("AndroidManifest.xml is missing");
            }
            try (InputStream input = zip.getInputStream(entry)) {
                ByteArrayOutputStream output = new ByteArrayOutputStream();
                byte[] buffer = new byte[8192];
                int count;
                while ((count = input.read(buffer)) != -1) {
                    if (output.size() + count > MAX_MANIFEST_BYTES) {
                        throw new IOException("AndroidManifest.xml is too large");
                    }
                    output.write(buffer, 0, count);
                }
                return parse(output.toByteArray());
            }
        }
    }

    private static Info parse(byte[] data) throws IOException {
        if (data.length < 8) {
            throw new IOException("Manifest is too short");
        }
        int fileType = u16(data, 0);
        int fileHeaderSize = u16(data, 2);
        long fileSize = u32(data, 4);
        if (fileType != RES_XML_TYPE || fileHeaderSize < 8 || fileHeaderSize > data.length
            || fileSize < fileHeaderSize || fileSize > data.length) {
            throw new IOException("Invalid binary XML header");
        }

        int end = (int) fileSize;
        StringPool strings = null;
        int[] resourceIds = new int[0];
        Info manifestInfo = null;
        Set<String> permissions = new LinkedHashSet<>();
        int position = fileHeaderSize;
        while (position + 8 <= end) {
            int type = u16(data, position);
            int headerSize = u16(data, position + 2);
            long chunkSizeLong = u32(data, position + 4);
            if (chunkSizeLong < 8 || headerSize < 8 || headerSize > chunkSizeLong
                || position + chunkSizeLong > end) {
                throw new IOException("Invalid chunk in manifest");
            }
            int chunkSize = (int) chunkSizeLong;
            if (type == RES_STRING_POOL_TYPE) {
                strings = StringPool.parse(data, position, chunkSize);
            } else if (type == RES_XML_RESOURCE_MAP_TYPE) {
                int count = (chunkSize - headerSize) / 4;
                resourceIds = new int[count];
                for (int i = 0; i < count; i++) {
                    resourceIds[i] = (int) u32(data, position + headerSize + i * 4);
                }
            } else if (type == RES_XML_START_ELEMENT_TYPE) {
                if (strings == null) {
                    throw new IOException("Missing string pool in manifest");
                }
                String elementName = elementName(data, position, headerSize, chunkSize, strings);
                if ("manifest".equals(elementName)) {
                    manifestInfo = parseManifestElement(
                        data, position, headerSize, chunkSize, strings, resourceIds);
                } else if ("uses-permission".equals(elementName)
                    || "uses-permission-sdk-23".equals(elementName)) {
                    String permission = parseAndroidNameAttribute(
                        data, position, headerSize, chunkSize, strings, resourceIds);
                    if (permission != null && !permission.isEmpty()) {
                        permissions.add(permission);
                    }
                }
            }
            position += chunkSize;
        }
        if (manifestInfo == null) {
            throw new IOException("No manifest element found");
        }
        if (permissions.isEmpty()) {
            return manifestInfo;
        }
        return new Info(manifestInfo.packageName, manifestInfo.versionCode,
            manifestInfo.versionName, manifestInfo.splitName, new ArrayList<>(permissions));
    }

    private static String elementName(byte[] data, int chunkStart, int headerSize,
                                        int chunkSize, StringPool strings) throws IOException {
        if (headerSize < 16) {
            throw new IOException("Invalid XML element header");
        }
        int extStart = chunkStart + headerSize;
        if (extStart + 8 > chunkStart + chunkSize) {
            throw new IOException("Truncated element header");
        }
        return strings.get((int) u32(data, extStart + 4));
    }

    private static Info parseManifestElement(byte[] data, int chunkStart, int headerSize,
                                             int chunkSize, StringPool strings, int[] resourceIds)
        throws IOException {
        if (headerSize < 16) {
            throw new IOException("Invalid XML element header");
        }
        int extStart = chunkStart + headerSize;
        String elementName = strings.get((int) u32(data, extStart + 4));
        if (!"manifest".equals(elementName)) {
            throw new IOException("Root element is not manifest");
        }

        int attributeStart = u16(data, extStart + 8);
        int attributeSize = u16(data, extStart + 10);
        int attributeCount = u16(data, extStart + 12);
        if (attributeSize < 20) {
            throw new IOException("Invalid attribute size");
        }
        int attributesPosition = extStart + attributeStart;
        int chunkEnd = chunkStart + chunkSize;

        String packageName = null;
        String splitName = null;
        Long versionCode = null;
        String versionName = null;

        for (int i = 0; i < attributeCount; i++) {
            int position = attributesPosition + i * attributeSize;
            if (position + 20 > chunkEnd) {
                throw new IOException("Truncated attribute");
            }
            int namespaceIndex = (int) u32(data, position);
            int nameIndex = (int) u32(data, position + 4);
            int rawValueIndex = (int) u32(data, position + 8);
            int dataType = data[position + 15] & 0xff;
            int valueData = (int) u32(data, position + 16);

            String name = strings.get(nameIndex);
            String namespace = strings.getOrNull(namespaceIndex);
            int resourceId = nameIndex >= 0 && nameIndex < resourceIds.length
                ? resourceIds[nameIndex] : 0;
            boolean androidAttribute = ANDROID_NAMESPACE.equals(namespace);

            if ("package".equals(name) && namespace == null) {
                packageName = stringValue(dataType, rawValueIndex, valueData, strings);
            } else if ("split".equals(name) && namespace == null) {
                splitName = stringValue(dataType, rawValueIndex, valueData, strings);
            } else if (resourceId == ATTR_VERSION_CODE
                || (androidAttribute && "versionCode".equals(name))) {
                if (dataType == TYPE_INT_DEC || dataType == TYPE_INT_HEX) {
                    versionCode = valueData & 0xffffffffL;
                } else if (dataType == TYPE_STRING) {
                    try {
                        versionCode = Long.parseLong(strings.get(valueData));
                    } catch (RuntimeException ignored) {
                        // Leave as missing; validation below rejects the archive.
                    }
                }
            } else if (resourceId == ATTR_VERSION_NAME
                || (androidAttribute && "versionName".equals(name))) {
                versionName = stringValue(dataType, rawValueIndex, valueData, strings);
            }
        }

        if (packageName == null || packageName.isEmpty() || versionCode == null) {
            throw new IOException("Manifest is missing package or versionCode");
        }
        return new Info(packageName, versionCode, versionName, splitName);
    }

    private static String parseAndroidNameAttribute(byte[] data, int chunkStart, int headerSize,
                                                     int chunkSize, StringPool strings,
                                                     int[] resourceIds) throws IOException {
        if (headerSize < 16) {
            throw new IOException("Invalid XML element header");
        }
        int extStart = chunkStart + headerSize;
        int attributeStart = u16(data, extStart + 8);
        int attributeSize = u16(data, extStart + 10);
        int attributeCount = u16(data, extStart + 12);
        if (attributeSize < 20) {
            throw new IOException("Invalid attribute size");
        }
        int attributesPosition = extStart + attributeStart;
        int chunkEnd = chunkStart + chunkSize;
        for (int i = 0; i < attributeCount; i++) {
            int position = attributesPosition + i * attributeSize;
            if (position + 20 > chunkEnd) {
                throw new IOException("Truncated attribute");
            }
            int namespaceIndex = (int) u32(data, position);
            int nameIndex = (int) u32(data, position + 4);
            int rawValueIndex = (int) u32(data, position + 8);
            int dataType = data[position + 15] & 0xff;
            int valueData = (int) u32(data, position + 16);

            String name = strings.get(nameIndex);
            String namespace = strings.getOrNull(namespaceIndex);
            int resourceId = nameIndex >= 0 && nameIndex < resourceIds.length
                ? resourceIds[nameIndex] : 0;
            if (resourceId == ATTR_NAME
                || (ANDROID_NAMESPACE.equals(namespace) && "name".equals(name))) {
                return stringValue(dataType, rawValueIndex, valueData, strings);
            }
        }
        return null;
    }

    private static String stringValue(int dataType, int rawValueIndex, int valueData,
                                      StringPool strings) throws IOException {
        if (dataType == TYPE_STRING) {
            return strings.get(valueData);
        }
        if (rawValueIndex != NO_INDEX) {
            return strings.get(rawValueIndex);
        }
        return null;
    }

    private static int u16(byte[] data, int position) {
        return (data[position] & 0xff) | ((data[position + 1] & 0xff) << 8);
    }

    private static long u32(byte[] data, int position) {
        return (data[position] & 0xffL)
            | ((data[position + 1] & 0xffL) << 8)
            | ((data[position + 2] & 0xffL) << 16)
            | ((data[position + 3] & 0xffL) << 24);
    }

    private static final class StringPool {
        private final String[] strings;

        private StringPool(String[] strings) {
            this.strings = strings;
        }

        String get(int index) throws IOException {
            String value = getOrNull(index);
            if (value == null) {
                throw new IOException("Invalid string pool index");
            }
            return value;
        }

        String getOrNull(int index) {
            if (index < 0 || index >= strings.length) {
                return null;
            }
            return strings[index];
        }

        static StringPool parse(byte[] data, int chunkStart, int chunkSize) throws IOException {
            if (chunkSize < 28) {
                throw new IOException("String pool is too short");
            }
            int headerSize = u16(data, chunkStart + 2);
            int stringCount = (int) u32(data, chunkStart + 8);
            int flags = (int) u32(data, chunkStart + 16);
            int stringsStart = (int) u32(data, chunkStart + 20);
            int chunkEnd = chunkStart + chunkSize;
            int offsetsStart = chunkStart + headerSize;
            int stringDataStart = chunkStart + stringsStart;
            if (headerSize < 28 || stringCount < 0 || offsetsStart + stringCount * 4 > chunkEnd
                || stringsStart < headerSize || stringDataStart > chunkEnd) {
                throw new IOException("Invalid string pool header");
            }

            boolean utf8 = (flags & 0x0100) != 0;
            String[] strings = new String[stringCount];
            for (int i = 0; i < stringCount; i++) {
                long offsetLong = u32(data, offsetsStart + i * 4);
                if (offsetLong > chunkEnd - stringDataStart) {
                    throw new IOException("Invalid string offset");
                }
                int position = stringDataStart + (int) offsetLong;
                if (utf8) {
                    int[] cursor = new int[]{position};
                    readUtf8Length(data, cursor, chunkEnd); // UTF-16 length, not needed here
                    int byteLength = readUtf8Length(data, cursor, chunkEnd);
                    position = cursor[0];
                    if (byteLength < 0 || position + byteLength > chunkEnd) {
                        throw new IOException("Truncated UTF-8 string");
                    }
                    strings[i] = new String(data, position, byteLength, StandardCharsets.UTF_8);
                } else {
                    if (position + 2 > chunkEnd) {
                        throw new IOException("Truncated UTF-16 length");
                    }
                    int length = u16(data, position);
                    position += 2;
                    if ((length & 0x8000) != 0) {
                        if (position + 2 > chunkEnd) {
                            throw new IOException("Truncated UTF-16 length");
                        }
                        length = ((length & 0x7fff) << 16) | u16(data, position);
                        position += 2;
                    }
                    int byteLength = length * 2;
                    if (length < 0 || position + byteLength > chunkEnd) {
                        throw new IOException("Truncated UTF-16 string");
                    }
                    strings[i] = new String(data, position, byteLength, StandardCharsets.UTF_16LE);
                }
            }
            return new StringPool(strings);
        }

        private static int readUtf8Length(byte[] data, int[] cursor, int end) throws IOException {
            int position = cursor[0];
            if (position >= end) {
                throw new IOException("Truncated UTF-8 length");
            }
            int first = data[position++] & 0xff;
            if ((first & 0x80) != 0) {
                if (position >= end) {
                    throw new IOException("Truncated UTF-8 length");
                }
                first = ((first & 0x7f) << 8) | (data[position++] & 0xff);
            }
            cursor[0] = position;
            return first;
        }
    }
}
