# Maps → Kieslect Ks2

App Android đọc thông báo dẫn đường Google Maps và gửi chỉ dẫn ngắn
(ví dụ "<- 200m · Nguyễn Trãi") lên đồng hồ Kieslect Ks2 qua Bluetooth, dùng
protocol IDO V3 đã reverse-engineer ngày 2026-12-17. Đồng hồ hiện chỉ
dẫn ngay ở màn hình đầu và rung như thông báo thường.

## Cài đặt

1. Copy `ks2-maps-nav-debug.apk` vào điện thoại, mở để cài.
   Android sẽ hỏi cho phép cài từ nguồn này — đồng ý.
   (APK debug tự ký, không qua Play Store.)
2. Mở app, cấp quyền **Bluetooth** (và thông báo nếu được hỏi).
3. Bấm **"Cấp quyền đọc thông báo"** → bật **Maps → Ks2** trong
   danh sách Notification access.
4. Bấm **"Tắt tối ưu pin cho app này"** → cho phép. realme hay giết
   app nền; nếu vẫn bị giết, vào Cài đặt → Pin → app này → chọn
   không hạn chế / cho chạy nền, và khóa app trong màn hình đa nhiệm.

## Chạy song song với KS OS

Đã kiểm chứng trên máy thật: app này và KS OS cùng kết nối Ks2 một
lúc được (Android gộp các GATT client trên cùng một link BLE), thông
báo cả hai phía vẫn tới đủ. Không cần buộc dừng KS OS, không cần
ngắt kết nối sau khi dùng.

App tự kết nối khi bắt đầu dẫn đường và tự ngắt 30 giây sau khi
thông báo dẫn đường của Maps biến mất (hoặc 20 giây sau chỉ dẫn
"đến nơi"); nếu Maps đăng lại thông báo trong lúc chờ thì hủy ngắt.

Nên tắt thông báo **Google Maps** trong KS OS (Thiết bị → Thông báo)
để chỉ dẫn không bị trùng hai lần; KS OS vẫn lo thông báo app khác
và đồng bộ sức khỏe như thường.

## Dùng

1. Mở app → **Kết nối Ks2**. Trạng thái chuyển
   DISCONNECTED → CONNECTING → CONNECTED → **READY** là xong
   (READY = đã bật notify + gửi lệnh bật mọi loại thông báo).
2. Bấm **"Gửi thử mũi tên ASCII"** — đồng hồ phải hiện + rung.
3. Mở Google Maps, bắt đầu dẫn đường. Mỗi khi đổi chỉ dẫn, hoặc
   khoảng cách qua mốc 500/300/200/150/100/80/50/30 m, app gửi
   thông báo lên đồng hồ: mũi tên ASCII (<- trái, -> phải, ^ thẳng,
   U quay đầu, </ /> chếch, O vòng xuyến, * đến nơi) + khoảng cách
   + tên đường hiện ngay; càng gần chỗ rẽ rung càng nhiều lần
   (≤150 m: 2 lần, ≤80 m: 3 lần). Chạm vào đồng hồ để xem câu đầy
   đủ kèm ETA còn bao nhiêu phút/km.
4. Log trong app cho thấy thông báo Maps đã đọc và reply của đồng hồ.

## Test không cần chạy xe

- Nút **Gửi thử** là đủ để kiểm tra kết nối + hiển thị + rung.
- Test đường Maps thật: mở Google Maps → chọn điểm đến gần →
  **Bắt đầu** dẫn đường, rồi đi bộ một đoạn ngắn, hoặc dùng
  chế độ xem trước tuyến đường. Lưu ý: thông báo dẫn đường chỉ
  xuất hiện khi đang dẫn đường thật; xem trước có thể không sinh
  thông báo. Cách chắc ăn là đi bộ/chạy xe tuyến ngắn quen thuộc.

## Giới hạn đã biết

- Chạy song song với KS OS được; nhớ tắt Maps trong KS OS tránh trùng.
- Câu chỉ dẫn bị cắt ngắn có chủ đích: gói dài quá ngưỡng đồng hồ
  không hiển thị (đã đo trên máy thật), nên app giữ tổng gói nhỏ —
  câu liếc nhanh ở màn hình đầu, chi tiết rút gọn khi chạm.
- Font màn hình bật của Ks2 thiếu glyph ơ/ư và mũi tên Unicode:
  app bỏ móc ơ/ư ở dòng hiện ngay (lịch sử vẫn đủ dấu) và dùng
  mũi tên ASCII.
- Parse chỉ dẫn dựa trên chữ trong thông báo Maps (tiếng Việt/Anh);
  Maps đổi định dạng thông báo thì có thể phải sửa parser.
- App giữ kết nối bằng foreground service; realme vẫn có thể giết
  nền nếu chưa tắt tối ưu pin.
- Chưa test chạy xe thật; mới kiểm chứng gói tin trên đồng hồ thật
  bằng nRF Connect và unit test khớp đúng gói đã chạy.

## Cho người build lại

Project ở `~/workspace/ks2-ble-re/app/` (Kotlin, một module).
Máy thường: `./gradlew assembleDebug`, test: `./gradlew testDebugUnitTest`.
Môi trường build bản này Gradle daemon không kết nối được nên dùng
`build-manual.sh` (kotlinc + aapt2 + d8 + apksigner).
Protocol: `~/workspace/ks2-ble-re/PROTOCOL.md`.
