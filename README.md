# Auto Water Leaves

Minecraft **1.21.11** için Fabric modu. Yaprak koyduğunda envanterindeki **su kovasıyla yaprağı otomatik suya batırır** (waterlogged yapar), sonra elindeki eşyayı geri verir.

> Fabric mod for Minecraft 1.21.11: when you place a leaf block, it automatically waterlogs it with a water bucket from your hotbar or inventory, then switches back to what you were holding.

## Özellikler

- Yaprak koyunca su kovasını hotbar'dan seçer; kova envanterdeyse envanteri açıp hotbar'daki slotunla yer değiştirir, envanteri kapatır; yaprağa kullanır, sonra eski eşyanı ve bakış yönünü geri getirir.
- Boş kova, su kovasının alındığı yere geri döner.
- Su kovası yoksa ekranın altında uyarı verir.
- **Tuşlar** (Ayarlar → Kontroller → Auto Water Leaves):
  - **J**: modu aç / kapat
  - **Ayarları aç**: varsayılan atanmamış
- **Mod Menu** desteği: Mods listesinden ayar ekranını açabilirsin.
- Ayarlar: modu aç/kapat, envanterden de al, bilgi mesajları, gecikme. `config/autowaterleaves.json` dosyasına kaydedilir.
- Tamamen istemci taraflı: sunucuda kurulu olması gerekmez.
- **Gecikme ayarı** (0-10 tick, varsayılan 3): iş adımlara bölünür ve aralarda beklenir. Kamera kısa bir an yaprağa döner ve kova normal sağ tık sırasıyla kullanılır (ekstra paket yok), böylece sunucu bunu normal oyuncu hareketi olarak görür. Sunucu suyu reddederse bir kez daha dener; yine olmazsa gecikmeyi artır.

## Kurulum

1. Minecraft 1.21.11 için [Fabric Loader](https://fabricmc.net/use/) kur (0.16+).
2. [Fabric API](https://modrinth.com/mod/fabric-api) ve [Releases](https://github.com/Dream19946/autowaterleaves/releases) sayfasındaki `autowaterleaves-x.y.z.jar` dosyasını `mods` klasörüne at.
3. İsteğe bağlı: ayar ekranı için [Mod Menu](https://modrinth.com/mod/modmenu).

> Not: Mod, senin yapacağın tıklamaları otomatik yapar. Anti-cheat'i olan sunucularda bu fark edilebilir; sunucunun kurallarına dikkat et.

## Derleme

Java 25 gerekir (Gradle için; mod Java 21 ile çalışır).

```
./gradlew build
```

Jar: `build/libs/autowaterleaves-<sürüm>.jar`

## Lisans

MIT
