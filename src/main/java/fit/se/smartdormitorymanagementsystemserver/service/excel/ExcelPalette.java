package fit.se.smartdormitorymanagementsystemserver.service.excel;

import java.util.regex.Pattern;

/**
 * Bảng màu cho file Excel, dựng từ màu sidebar người dùng đang chọn trên giao diện
 * để file xuất ra cùng tông với hệ thống.
 */
public final class ExcelPalette {
    /** Màu sidebar mặc định của hệ thống (navy). */
    public static final String DEFAULT_ACCENT = "#0d1e4c";

    private static final Pattern HEX = Pattern.compile("^#[0-9a-fA-F]{6}$");

    private final int[] accent;

    /** Bảng màu từ màu nhấn RGB. */
    private ExcelPalette(int[] accent) {
        this.accent = accent;
    }

    /** Bảng màu từ mã màu #RRGGBB; sai định dạng thì dùng màu mặc định. */
    public static ExcelPalette fromHex(String hex) {
        String value = hex == null || !HEX.matcher(hex).matches() ? DEFAULT_ACCENT : hex;
        return new ExcelPalette(new int[] {
            Integer.parseInt(value.substring(1, 3), 16),
            Integer.parseInt(value.substring(3, 5), 16),
            Integer.parseInt(value.substring(5, 7), 16)
        });
    }

    /** Nền dòng tiêu đề cột và chữ tiêu đề file. */
    public byte[] accent() {
        return rgb(accent);
    }

    /** Nền nhạt cho dòng xen kẽ (pha màu chủ đạo với trắng). */
    public byte[] stripe() {
        return mixWithWhite(0.94);
    }

    /** Viền ô, nhạt hơn màu chủ đạo. */
    public byte[] border() {
        return mixWithWhite(0.78);
    }

    /** Nền ô ghi chú trong file mẫu. */
    public byte[] note() {
        return mixWithWhite(0.88);
    }

    /** Màu nhấn pha trắng theo tỷ lệ (màu nhạt cho dòng xen kẽ). */
    private byte[] mixWithWhite(double whiteRatio) {
        int[] mixed = new int[3];
        for (int i = 0; i < 3; i++) {
            mixed[i] = (int) Math.round(accent[i] * (1 - whiteRatio) + 255 * whiteRatio);
        }
        return rgb(mixed);
    }

    /** Màu RGB dạng mảng byte cho POI. */
    private static byte[] rgb(int[] channels) {
        return new byte[] {(byte) channels[0], (byte) channels[1], (byte) channels[2]};
    }
}
