# Asansör Fiziği Simülasyonu

Java kullanılarak geliştirilen bu proje, Dünya üzerindeki yerçekimi değişimini ve ivmeli asansör hareketinin cisimlerin görünen ağırlığı üzerindeki etkisini görselleştiren etkileşimli bir fizik simülasyonudur.

## Proje Hakkında

Projenin temel amacı, fizik derslerinde öğrenilen yerçekimi, ivme ve ağırlık kavramlarını görsel ve etkileşimli bir ortamda incelemektir.

Kullanıcı, 3D Dünya haritası üzerinden farklı coğrafi konumları seçebilir ve bu konumlardaki yerçekimi değerlerini gözlemleyebilir. Ayrıca asansörün hareketini ve ivmesini değiştirerek kabin içerisindeki cismin görünen ağırlığının nasıl etkilendiğini inceleyebilir.

## Özellikler

- **3D Dünya Haritası:** Dünya küresi üzerinde farklı konumları seçebilme ve haritayı döndürebilme.
- **Uydu Görüntüleri:** Dünya yüzeyini gerçek uydu görüntüleriyle inceleyebilme.
- **Yerçekimi Hesaplaması:** Seçilen coğrafi konuma göre yerçekimi değerini hesaplama.
- **Asansör Simülasyonu:** Yukarı, aşağı ve sabit hareket durumlarını inceleme.
- **İvme Kontrolü:** Asansörün ivmesini kullanıcı tarafından değiştirebilme.
- **Yaylı Terazi:** Asansör ivmesine bağlı olarak cismin görünen ağırlığındaki değişimi gözlemleme.
- **Mekanik Görselleştirme:** Kabin, karşı ağırlık, motor, makara, halat ve ray sistemini inceleme.
- **Anlık Ölçümler:** Yerçekimi, kuvvet, hız ve ivme değerlerini takip edebilme.

## Kullanılan Teknolojiler

- Java
- Java Swing
- Java 2D Graphics
- Esri World Imagery (uydu görüntüleri)

## Fiziksel Temel

Asansör içerisinde bulunan bir cismin yaylı terazide gösterdiği değer, asansörün ivmesine bağlıdır. Burada önemli olan asansörün hareket yönü değil, ivmenin yönüdür.

Yukarı yönü pozitif kabul ettiğimizde genel formül:

\[
T=m(g+a)
\]

Asansörün ivme durumlarına göre:

- **Yukarı yönlü ivmelenme:** \(T=m(g+a)\)
- **Aşağı yönlü ivmelenme:** \(T=m(g-a)\)
- **Sabit hızla hareket veya durma:** \(T=mg\)
- **Serbest düşme:** \(T=0\)

**Formülde kullanılan değişkenler:**

- \(T\): Yaylı terazinin gösterdiği kuvvet (Newton)
- \(m\): Cismin kütlesi (kilogram)
- \(g\): Yerçekimi ivmesi (m/s²)
- \(a\): Asansörün ivmesi (m/s²)

Asansör yukarı yönde ivmelendiğinde cismin görünen ağırlığı artar. Aşağı yönde ivmelendiğinde ise azalır. Sabit hızla hareket ettiğinde veya durduğunda görünen ağırlık normal ağırlığına eşit olur.

## Çalıştırma

1. Projeyi GitHub üzerinden bilgisayarınıza indirin.
2. Bilgisayarınızda Java JDK kurulu olduğundan emin olun.
3. Projeyi Eclipse gibi bir Java IDE'sinde açın.
4. Gerekli paket ve sınıf düzenini koruyarak ana Java sınıfını çalıştırın.
5. Uydu görüntülerinin yüklenmesi için internet bağlantısı sağlayın.

## Geliştirici

**Kaan Karagülle**

Bilişim Sistemleri Mühendisliği Öğrencisi

---

Bu proje, Java programlama ve fizik konularında öğrendiklerimi uygulamaya dökmek ve etkileşimli bir simülasyon geliştirmek amacıyla hazırlanmıştır.
