# Pol (پل)

Your Android phone's calls, texts, contacts and call history on your iPhone —
over an end-to-end encrypted Bluetooth link between the two phones. No server,
no account, no licence: everything stays on your own devices.

**Pol** is the bridge (پل): the Android phone that holds your SIM cards runs
the Pol app; your iPhone (or a second Android phone) runs the client and makes
calls, sends and reads texts, and sees contacts and call history as if the
SIMs were in it.

- **Android phone (the one with the SIMs):** `Pol-<version>.apk`
- **iPhone:** `Pol-<version>-unsigned.ipa` — sideload it with your own Apple ID
  (a free account signs it for 7 days; refresh it before then, your pairing
  and data are kept).
- **Second Android phone instead of an iPhone:** `Pol-Client-<version>.apk`

Every extra feature lives behind its own switch in the in-app **control
panel**, and every switch is **off until you turn it on**: internet sharing,
carrier codes (USSD), find my phone, ringer mode, Wi-Fi file transfer, the
iPhone Live Activity, demo mode and call-audio choices. Bridged calls, texts
and contacts are the always-on base.

📖 **راهنمای قدم‌به‌قدم فارسی:** [سایت راهنمای پُل](https://eblis67.github.io/pol/guide/) — نصب و راه‌اندازی، قدم‌به‌قدم و با عکس.

## آخرین تغییرات

**نسخه ۱.۴.۱۴:**

- ✅ **تماس از آیفون بالاخره می‌رسد** — درخواست تماس می‌رسید و قبول می‌شد، ولی اندروید بدون خطا تماسی نمی‌ساخت. حالا اندروید چک می‌کند که واقعاً تماسی ساخته شده یا نه؛ اگر نه، یک بار دیگر با سیم پیش‌فرض گوشی امتحان می‌کند؛ اگر باز هم نشد، آیفون بلافاصله می‌گوید «تماس شروع نشد».
- ✅ **دکمهٔ «شروع» دستیار صدا دلیل خرابی را نشان می‌دهد و جفت کردن دوباره ممکن شد** — دیگر راه‌اندازی یک‌بارمصرف نیست؛ گزارش مشکل هم واقعاً چک می‌کند که اشکال‌زدایی الان وصل می‌شود یا نه.
- ✅ **پیام‌ها از همان باز شدن اول سریع می‌آیند** — فهرست گفتگوها از وقتی برنامه روشن می‌شود، در پس‌زمینه آماده می‌شود؛ و اگر بارگذاری گیر کند، بعد از بیست ثانیه دکمهٔ «تلاش دوباره» نشان داده می‌شود.
- ✅ **غیرفعال کردن پُل** — دکمه‌ای روی صفحهٔ اصلی اندروید که پُل را کامل خاموش می‌کند؛ موقع خاموش کردن، صدا به حالت قبل برمی‌گردد و اتصال قطع می‌ماند تا دوباره فعالش کنی.
- ✅ **بررسی داغ شدن گوشی** — همهٔ حلقه‌های تلاش دوباره بررسی شدند؛ وقتی اتصال پایدار خراب است، بی‌وقفه نمی‌کوبند و آیفون در استفادهٔ عادی گرم نمی‌شود.

📦 [دانلود نسخهٔ ۱.۴.۱۴ از گیتهاب](https://github.com/eblis67/pol/releases/tag/v1.4.14)

تاریخچهٔ کامل نسخه‌ها: [CHANGELOG](CHANGELOG.md)

## امکانات پُل

پُل گوشی اندرویدیِ سیم‌کارت‌دار را به آیفون (یا یک گوشی اندرویدی دیگر) وصل می‌کند تا تماس‌ها، پیامک‌ها و مخاطب‌های آن گوشی روی گوشیِ دستتان باشد. امکاناتش، دانه‌دانه:

### تماس‌ها

- ✅ **تماس ورودی روی گوشی شما** — وقتی کسی به سیم‌کارت‌ها زنگ می‌زند، آیفونتان زنگ می‌خورد؛ حتی روی صفحهٔ قفل، با همان صفحهٔ تماس همیشگی گوشی.
- ✅ **صدای دوطرفه** — از روی آیفون یا کلاینت اندروید جواب می‌دهید و حرف می‌زنید؛ نگه‌داشتن تماس، بی‌صدا کردن، بلندگو و انتظار تماس هم مثل تلفن معمولی کار می‌کند.
- ✅ **انتخاب سیم‌کارت برای هر تماس** — اگر دو سیم‌کارت دارید، موقع زنگ زدن می‌پرسد تماس با کدام سیم‌کارت برود؛ گزینهٔ «پیش‌فرض» هم هست که همان سیم پیش‌فرض خود گوشی را به کار می‌گیرد.
- ✅ **جابه‌جایی صدا** — اگر هدست یا سیستم ماشین وصل باشد، صدای تماس را بین آیفون، بلندگو و هدست جابه‌جا می‌کنید.
- ✅ **زنگ زدن از برنامه‌های دیگر** — شماره‌ای را که در سافاری، ایمیل یا هر برنامه‌ای می‌بینید می‌توانید با پُل بگیرید؛ اول از شما می‌پرسد و خودش سرخود زنگ نمی‌زند.

### پیامک‌ها

- ✅ **خواندن و فرستادن پیامک از گوشی شما** — پیامک‌های هر دو سیم‌کارت را روی آیفون یا کلاینت اندروید می‌خوانید و از همان‌جا جواب می‌دهید.
- ✅ **پُل، برنامهٔ پیامک و تلفن خود گوشی** — روی گوشی سیم‌کارت‌دار، پُل می‌تواند برنامهٔ پیش‌فرض پیامک و تلفن باشد و صندوق پیامک خودش را هم دارد.
- ✅ **نوشتن پیامک تازه** — در صندوق پیامک پُل دکمهٔ «پیامک جدید» هست: شماره را تایپ کنید (ارقام فارسی هم قبول است) یا از مخاطب‌ها انتخاب کنید و سیم‌کارت فرستنده را هم برگزینید.
- ✅ **هم‌گامی خوانده‌شدن** — پیامکی را روی یک گوشی بخوانید، روی گوشی دیگر هم خوانده‌شده حساب می‌شود و نشان خوانده‌نشده‌اش می‌رود.
- ✅ **کپی سریع کد یک‌بارمصرف** — کدی که در پیامک می‌آید در گفتگو برجسته دیده می‌شود و با یک لمس کپی می‌شود.
- ✅ **اعلان فقط برای پیامک واقعاً تازه** — پیامک‌های قدیمی موقع هم‌گام‌سازی دوباره اعلان نمی‌دهند و گوشی را شلوغ نمی‌کنند.

### مخاطب‌ها و تاریخچه

- ✅ **مخاطب‌ها و تاریخچهٔ تماس روی همهٔ گوشی‌ها** — مخاطب‌های گوشی سیم‌کارت‌دار و فهرست تماس‌هایش (ورودی، خروجی و ازدست‌رفته) روی آیفون، کلاینت اندروید و خود گوشی هست؛ تماس‌های ازدست‌رفته با رنگ هشدار دیده می‌شوند و زمان، مدت و سیم‌کارت هر تماس هم کنارش نوشته است.
- ✅ **تماس و پیامک از روی فهرست** — روی هر تماس یا مخاطب بزنید، همان‌جا گزینهٔ تماس و پیامک می‌آید.
- ✅ **نام دلخواه برای سیم‌کارت‌ها** — برای هر سیم‌کارت اسم خودتان را بگذارید (مثلاً «همراه اول» یا «ایرانسل») تا همه‌جا، روی هر دو گوشی، با همان اسم دیده شود.

### وضعیت و اعلان‌ها

- ✅ **کارت وضعیت روی صفحهٔ قفل آیفون** — اپراتورهای هر دو سیم‌کارت، باتری گوشی اندرویدی و وضعیت اتصال را بدون باز کردن برنامه می‌بینید.
- ✅ **سلامت اتصال** — کارتی نشان می‌دهد اتصال برقرار است یا در حال بررسی، آخرین بار کی از گوشی دیگر خبر رسیده و امروز چند بار اتصال قطع شده است.
- ✅ **اعلان پیامک و تماس ازدست‌رفته در کلاینت اندروید** — کلاینت اندروید برای پیامک تازه و تماس ازدست‌رفته اعلان می‌دهد و صفحهٔ اتصالش باتری و آنتن گوشی اصلی را هم نشان می‌دهد.
- ✅ **یادآوری تمدید نصب آیفون** — چون نصب آیفون با حساب رایگان فقط ۷ روز اعتبار دارد، روز ششم یادآوری می‌آید تا به‌موقع از کامپیوتر تازه‌اش کنید و برنامه از کار نیفتد.

### کنترل و شخصی‌سازی

- ✅ **تابلوی کنترل؛ هر امکان، کلید خودش** — هر امکان اضافه کلید جدا دارد و همه از اول خاموش‌اند: اشتراک اینترنت، کدهای دستوری اپراتور (USSD)، پیدا کردن گوشی با زنگ، حالت زنگ گوشی، انتقال فایل با وای‌فای، کارت وضعیت صفحهٔ قفل و انتخاب‌های صدای تماس. تا خودتان روشن نکنید، هیچ‌کدام کار نمی‌کنند.
- ✅ **حالت نمایشی (دمو)** — اولین کلید تابلوست؛ برنامه را با داده‌های نمونه نشان می‌دهد تا بدون سیم‌کارت واقعی، همه‌جایش را ببینید و امتحان کنید.
- ✅ **کنترل از راه دور گوشی اصلی** — از صفحهٔ اتصال کلاینت اندروید می‌توانید هات‌اسپات، اینترنت همراه و حالت هواپیمای گوشی سیم‌کارت‌دار را روشن و خاموش کنید.
- ✅ **دو گوشی هم‌زمان** — آیفون و کلاینت اندروید می‌توانند هر دو به گوشی اصلی وصل باشند؛ تماس را با هر کدام که خواستید برمی‌دارید.
- ✅ **ظاهر خودکار** — رنگ برنامه خودش با حالت روشن و تاریک گوشی هماهنگ می‌شود.

### امنیت و حریم خصوصی

- ✅ **کاملاً آفلاین و بدون حساب** — هیچ سرور، حساب کاربری و اشتراکی در کار نیست؛ دو گوشی فقط با بلوتوث و مستقیم با هم حرف می‌زنند.
- ✅ **ارتباط رمزنگاری‌شده** — گفت‌وگوی دو گوشی سرتاسر رمزنگاری شده است و کلیدها هنگام جفت‌شدن با یک کد QR رد و بدل می‌شوند.
- ✅ **داده‌ها فقط روی گوشی‌های خودتان** — تماس‌ها، پیامک‌ها و مخاطب‌ها هرگز از گوشی‌های شما بیرون نمی‌روند.

در یک کلام: پُل کاملاً آفلاین است و همه‌چیز فقط روی گوشی‌های خودتان می‌ماند؛ تنها چیزی که ندارد پیامک چندرسانه‌ای (MMS) و پیام گروهی است.

## The three apps

**The hub** (`Pol-<version>.apk`, app id `app.pol.android`) runs on the
Android phone that holds the SIM cards. It places and receives the real
calls and texts on its SIMs — it is that phone's own dialler and, when you
make it the default, its SMS app too — and serves the clients over the
link.

**The iPhone client** (`Pol-<version>-unsigned.ipa`, app id `app.pol.ios`)
is the client described above: calls, texts, contacts and call history
from the hub, with the hub's status on the lock screen as a Live Activity.

**The Android client** (`Pol-Client-<version>.apk`, app id
`app.pol.client`) runs on a second Android phone or tablet (Android 10 or
later) and does the same job as the iPhone app. It pairs with the hub by
scanning the QR code the hub shows — the same handshake, keys and
encrypted Bluetooth link — and then shows the hub's calls, texts,
contacts and call history: answer and place calls with audio both ways
(in its own call screen, or through the phone's own Phone app), read and
send texts from either SIM, browse contacts and recents, and run carrier
(USSD) codes. It also gets notifications for new texts and missed calls,
and its Link screen shows the hub's battery and signal and carries the
same remote switches (hotspot, mobile data, airplane mode and more). The
hub accepts the iPhone and the Android client at the same time, so both
can stay paired and you pick up the call on either. Like the iPhone app,
it has no MMS, RCS or group messages. Full details:
[docs/ANDROID-CLIENT.md](docs/ANDROID-CLIENT.md).

Step by step: [Install guide](docs/INSTALL.md) ·
[راهنمای فارسی](docs/fa/README.md)

## Screenshots

### Android — the phone with the SIMs (hub)

<table>
  <tr>
    <td align="center"><img src="docs/screenshots/android-home-full.jpg" width="190" alt="Pol hub home: connection, SMS, Calls and Contacts cards"><br><sub>Hub home</sub></td>
    <td align="center"><img src="docs/screenshots/android-control-panel.jpg" width="190" alt="Hub control panel in Persian, Demo first"><br><sub>Control panel</sub></td>
    <td align="center"><img src="docs/screenshots/android-setup-checklist.jpg" width="190" alt="Hub setup checklist, all steps done"><br><sub>Setup checklist</sub></td>
    <td align="center"><img src="docs/screenshots/android-call-audio.jpg" width="190" alt="Hub call-audio settings"><br><sub>Call audio</sub></td>
  </tr>
</table>

### iPhone — the client

<table>
  <tr>
    <td align="center"><img src="docs/screenshots/ios-lock-screen-live-activity.jpg" width="190" alt="Pol Live Activity on the iPhone lock screen: the Android phone's carriers and battery"><br><sub>Lock screen</sub></td>
    <td align="center"><img src="docs/screenshots/ios-control-panel.jpg" width="190" alt="Control panel on iPhone, Demo first, all switches off"><br><sub>Control panel</sub></td>
    <td align="center"><img src="docs/screenshots/ios-control-panel-demo.jpg" width="190" alt="Control panel on iPhone with Demo on"><br><sub>Demo on</sub></td>
    <td align="center"><img src="docs/screenshots/ios-contacts-demo.jpg" width="190" alt="Contacts on iPhone (demo mode)"><br><sub>Contacts</sub></td>
  </tr>
  <tr>
    <td align="center"><img src="docs/screenshots/ios-recents-demo.jpg" width="190" alt="Recents / call history on iPhone (demo mode)"><br><sub>Recents</sub></td>
    <td align="center"><img src="docs/screenshots/ios-messages-demo.jpg" width="190" alt="Messages on iPhone (demo mode)"><br><sub>Messages</sub></td>
    <td align="center"><img src="docs/screenshots/ios-keypad-demo.jpg" width="190" alt="Keypad on iPhone with SIM picker (demo mode)"><br><sub>Keypad</sub></td>
    <td align="center"><img src="docs/screenshots/ios-home-screen.jpg" width="190" alt="Pol on the iPhone home screen"><br><sub>Home screen</sub></td>
  </tr>
</table>

## Version 1.0.0

The first release under the Pol name: a fresh identity (new app ids, new
icon) over the same proven base — install it fresh once and pair the phones
again; from then on, updates install in place as usual.

## Building

From source: check out a release tag and follow [docs/BUILD.md](docs/BUILD.md).
The protocol between the phones is specified in
[protocol/PROTOCOL.md](protocol/PROTOCOL.md).

## قدردانی

پُل بر پایه‌ی پروژه‌ی متن‌باز **[Tether](https://github.com/amirwmr/tether)** ساخته شده است. از سازنده‌ی آن، **amirwmr**، صمیمانه سپاسگزاریم که این پروژه را آزاد و متن‌باز در اختیار همه گذاشت. 🙏

ما آن را به سلیقه‌ی شخصی خودمان ارتقا دادیم و با امکاناتی که می‌خواستیم، منتشرش کردیم.

## Licence

MIT — see [LICENSE](LICENSE).
