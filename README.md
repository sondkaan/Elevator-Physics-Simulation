# Asansör Fizik Simülasyonu
# Asansör Fizik Simülasyonu

![Asansör Fizik Simülasyonu](asansor-simulasyonu.png)

Java ile geliştirilen, Dünya üzerindeki yerçekimi değişimlerini ve ivmeli asansör hareketinin fiziksel etkilerini görselleştiren etkileşimli bir fizik simülasyonu.

## Proje Hakkında

Bu projenin amacı, fizik derslerinde öğrenilen yerçekimi, ivme, kuvvet ve görünür ağırlık kavramlarını görsel ve etkileşimli bir ortamda incelemektir.

Uygulama içerisinde kullanıcı, 3D Dünya haritası üzerinden farklı coğrafi konumları seçerek yerçekimi ivmesindeki değişimleri gözlemleyebilir. Ayrıca asansörün ivmesini ve hareket durumunu değiştirerek kabin içerisindeki bir cismin yaylı terazide göstereceği ağırlığın nasıl etkilendiğini inceleyebilir.

## Özellikler

- **3D Dünya Haritası:** Dünya küresi üzerinde farklı konumları seçme ve haritayı döndürme.
- **Uydu Görüntüleri:** Dünya yüzeyini gerçek uydu görüntüleri üzerinden inceleme.
- **Yerçekimi Hesaplama:** Seçilen coğrafi konuma göre yerçekimi ivmesini hesaplama.
- **Asansör Simülasyonu:** Asansörün yukarı, aşağı ve sabit hareket durumlarını gözlemleme.
- **İvme Kontrolü:** Asansörün ivmesini kullanıcı tarafından değiştirebilme.
- **Yaylı Terazi:** Asansörün ivmesine bağlı olarak cismin görünen ağırlığındaki değişimi inceleme.
- **Mekanik Görselleştirme:** Asansör kabini ve mekanik sistemin hareketini görsel olarak takip etme.
- **Anlık Ölçümler:** Yerçekimi, kuvvet, hız ve ivme değerlerini gerçek zamanlı görüntüleme.

## Kullanılan Teknolojiler

- Java
- Java Swing
- Java 2D Graphics
- Esri World Imagery (uydu görüntüleri)

## Fiziksel Temel

### 1. Asansörde Görünen Ağırlık

Asansör içerisindeki bir cismin yaylı terazide gösterdiği değer, cismin kütlesine, yerçekimi ivmesine ve asansörün ivmesine bağlıdır.

Yukarı yönü pozitif kabul edersek:

**Yukarı yönlü ivme:**

\[
T=m(g+a)
\]

**Aşağı yönlü ivme:**

\[
T=m(g-a)
\]

**Sabit hızla hareket veya durma:**

\[
T=mg
\]

**Serbest düşme:**

\[
T=0
\]

Burada önemli olan asansörün hareket yönü değil, ivmesinin yönüdür. Örneğin aşağı doğru hareket eden ancak yavaşlayan bir asansörün ivmesi yukarı yönlüdür.

### 2. Kullanılan Fiziksel Büyüklükler

- **T:** Yaylı terazinin gösterdiği kuvvet (Newton).
- **m:** Cismin kütlesi (kilogram).
- **g:** Yerçekimi ivmesi (m/s²).
- **a:** Asansörün ivmesi (m/s²).

Görünen ağırlık, cismin üzerine etki eden destek kuvvetidir. Bu nedenle yaylı terazinin gösterdiği değer Newton cinsinden ifade edilir.

### 3. Dünya Üzerinde Yerçekimi

Yerçekimi ivmesi Dünya'nın her noktasında aynı değildir. Dünya'nın dönmesi ve kutuplardan basık, ekvatordan şişkin geometriye sahip olması nedeniyle yerçekimi ivmesi enleme bağlı olarak değişir.

Genel olarak kutuplarda yerçekimi ivmesi ekvatora göre daha büyüktür.

Bu nedenle aynı kütleye sahip bir cismin ağırlığı, bulunduğu coğrafi konuma göre küçük farklılıklar gösterebilir.

## Kurulum ve Çalıştırma

1. Bu GitHub deposunu bilgisayarınıza indirin.
2. Bilgisayarınızda Java JDK kurulu olduğundan emin olun.
3. Proje dosyasını Eclipse gibi bir Java IDE'si ile açın.
4. Gerekli kaynak dosyasını bulun.
5. Ana sınıfı çalıştırarak simülasyonu başlatın.

**Not:** Gerçek uydu görüntülerinin yüklenebilmesi için internet bağlantısı gereklidir. İnternet bağlantısı olmadığında uygulama, mevcut çevrimdışı harita görüntüsünü kullanabilir.

## Geliştirici

**Kaan Karagülle**

Bilişim Sistemleri Mühendisliği Öğrencisi

Bu proje, Java programlama ve fizik bilgilerini uygulamaya aktarmak amacıyla geliştirilmiştir.

---

*Eğitim ve fiziksel kavramların görselleştirilmesi amacıyla geliştirilmiştir.*
