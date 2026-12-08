# Changelog

## Unreleased

## 1.4.14 — 2026-12-08

- **تماس از آیفون بالاخره می‌رسد** — نسخهٔ ۱.۴.۱۳ اتصال رو درست کرده بود، ولی تماس از آیفون هنوز به اندروید نمی‌رسید: درخواست تماس می‌رسید و قبول می‌شد، ولی بعدش هیچ تماسی ساخته نمی‌شد و هیچ خطایی هم نشون داده نمی‌شد. معلوم شد درخواست تماس رو اندروید می‌گرفت، ولی تلفنِ اندروید بدون اینکه خطایی بده، تماسی نمی‌ساخت — انگار شماره رو با حسابِ اشتباه می‌خواست بگیره. حالا اندروید اول چک می‌کنه که واقعاً تماسی ساخته شده یا نه؛ اگه نه، یه بار دیگه بدون مشخص کردن سیم امتحان می‌کنه (یعنی با سیم پیش‌فرض گوشی)؛ اگه باز هم نشد، آیفون بلافاصله می‌گه «تماس شروع نشد» به‌جای اینکه سی ثانیه بوق بزنه. و توی گزارشِ مشکل هم ثبت می‌شه که درخواست تماس به چی رسید و چی شد، تا دفعهٔ بعد معلوم باشه.
- **دکمهٔ «شروع» دستیار صدا دیگر بی‌صدا خراب نمی‌شود** — دکمهٔ شروعِ دستیار صدا وقتی خراب می‌شد، هیچی نمی‌گفت و انگار اصلاً زده نشده. حالا دلیلِ خراب شدن رو همون‌جا زیر دکمه نشون می‌ده (مثلاً «به اشکال‌زدایی وصل نشد»)، و جفت کردنِ دوباره هم از همون‌جا و از صفحهٔ راه‌اندازی ممکنه — دیگه راه‌اندازی یه‌بارمصرف نیست. گزارشِ مشکل هم به‌جای تیکِ قدیمیِ «جفت شده»، واقعاً چک می‌کنه که اشکال‌زدایی الان وصل می‌شه یا نه. و اگه راه‌اندازیِ دستیارِ تازه خراب بشه، دیگه اطلاعاتِ دستیارِ قبلیِ سالم رو از بین نمی‌بره.
- **پیام‌ها از همان باز شدن اول سریع می‌آیند** — باز کردن پیام‌ها دفعهٔ اول بیشتر از یه دقیقه طول می‌کشید (دفعهٔ دوم سریع بود)، چون فهرست گفتگوها از صفر ساخته می‌شد. حالا فهرست از همون وقتی که برنامه روشن می‌شه، توی پس‌زمینه آماده می‌شه؛ پس اولین باز کردن هم از دادهٔ آماده استفاده می‌کنه. و اگه بارگذاری گیر کنه، بعد از بیست ثانیه به‌جای چرخیدنِ بی‌پایان، دکمهٔ «تلاش دوباره» نشون داده می‌شه.
- **غیرفعال کردن پُل** — روی صفحهٔ اصلی اندروید دکمهٔ «غیرفعال کردن پُل» اضافه شد: پُل را کامل خاموش می‌کند — اول صدای گوشی به حالت قبل برمی‌گردد (میکروفن و صدای تماس که موقع تماس‌های پُل کم یا قطع می‌شد) و بعد اتصال قطع می‌ماند تا دوباره فعالش کنی. بستن برنامه به‌تنهایی صدا را برنمی‌گرداند، چون موقع بسته شدنِ ناگهانی فرصتی برای برگرداندن نیست؛ این دکمه راهِ مطمئنِ آن است. تنظیماتت سر جاشون می‌مونن.
- **بررسی داغ شدن گوشی** — همهٔ حلقه‌های تلاشِ دوباره و وصل شدنِ دوباره (باز شدنِ دوبارهٔ گوش‌دهندهٔ اتصال، شروعِ دوبارهٔ دستیار صدا، تلاشِ دوبارهٔ آیفون برای وصل شدن، و چک‌های دوره‌ای) بررسی شدن: همه‌شون فاصلهٔ درست دارن و وقتی اتصال پایدار خرابه، بی‌وقفه نمی‌کوبن؛ آیفون توی استفادهٔ عادی گرم نمی‌شه.

## 1.4.13 — 2026-12-08

- **اتصال پایدارتر شد؛ تماس از آیفون دیگر بی‌جواب نمی‌ماند** — وقتی از آیفون زنگ می‌زدی، صدای بوق می‌اومد ولی اندروید هیچ تماسی نمی‌گرفت و هیچ خطایی هم نشون داده نمی‌شد. علتش این بود که اتصال بین دو گوشی وسط کار می‌مرد و آیفون خبر نداشت: هر چند وقت یه بار چند بایت اضافه توی اتصال می‌اومد و کل اتصال رو می‌انداخت (توی گزارش‌ها بیست بار توی پنج روز، همیشه با همون نشونه)، بعد هم اندروید تا یک دقیقه طول می‌کشید تا دوباره گوش بده. حالا سه‌تا درست شد: اول، اتصال به‌جای اینکه با چند بایت اضافه بمیره، خودش رو دوباره سر خط می‌کنه و ادامه می‌ده؛ دوم، اندروید بعد از افتادن اتصال با فاصلهٔ درست دوباره گوش می‌ده تا زودتر وصل بشه؛ سوم، آیفون وقتی برنامه باز می‌شه اتصال رو چک می‌کنه، و اگه تماس بزنی و جوابی نیاد، بعد از چند ثانیه به‌جای بوقِ بی‌پایان می‌گه «ارتباط قطع است». رسیدن درخواست تماس هم حالا توی گزارش اتصال ثبت می‌شه تا دفعهٔ بعد معلوم باشه تماس به اندروید رسیده یا نه. و یک مورد دیگر که همان شب معلوم شد: تماسی که جا می‌موند، گاهی چند دقیقه بعد خودش گرفته می‌شد، بی‌اینکه کاری بکنی — درخواست تماس توی اتصالِ مرده گیر می‌کرد و دیر می‌رسید. حالا هر درخواست تماس تاریخِ ارسالش رو همراهش داره و اندروید تماسی رو که بیشتر از ۳۰ ثانیه از ارسالش گذشته باشه نمی‌گیره، و اگه وسط کار قطعش کنی، به اندروید هم می‌گه که اون درخواست رو بندازه دور.

## 1.4.12 — 2026-12-06

- **صفحهٔ پیام‌ها این بار واقعاً سریع شد** — نسخهٔ قبلی تکرارِ
  بارگذاری‌ها رو گرفته بود، ولی خودِ هر بار بارگذاری هنوز سنگین بود:
  فهرست گفتگوها هر بار کل پیام‌های گوشی رو می‌خوند تا ازشون خلاصه
  بسازه و برای هر گفتگو جدا دنبال اسم مخاطب می‌گشت، و صفحهٔ گفتگو
  هم همهٔ پیام‌های قدیمی رو یک‌جا می‌ساخت — برای فرستنده‌های
  پرپیام یعنی صدها پیام و کلی صبر کردن پشت نشونهٔ بارگذاری. حالا
  فهرست از جدول آمادهٔ خود سیستم خونده می‌شه و اسم‌ها با یه بار
  جست‌وجو پیدا می‌شن، و توی گفتگو اول فقط صد پیام آخر میاد؛
  قدیمی‌ترها با دکمهٔ «پیام‌های قدیمی‌تر» بالای گفتگو، هر بار صد
  تا صد تا بارگذاری می‌شن. کارهای پس‌زمینه‌ای که هم‌زمان روی
  پیام‌ها انجام می‌شد هم سبک‌تر شد تا موقع باز کردن پیام‌ها مزاحم
  بارگذاری نشه.

## 1.4.11 — 2026-12-06

- **کنترل‌پنل اندروید صفحهٔ جدا شد** — توی برنامهٔ اندروید، همهٔ
  کلیدهای قابلیت‌ها از صفحهٔ اصلی رفتن به یه صفحهٔ جدا به اسم
  «کنترل‌پنل»، مثل آیفون. صفحهٔ اصلی فقط وضعیت اتصال و کارت‌های
  پیامک‌ها، تماس‌ها و مخاطب‌ها رو نشون می‌ده و از کارت کنترل‌پنل وارد
  صفحه‌ش می‌شی. هیچ قابلیتی عوض نشده: همون کلیدها با همون ترتیب (دمو
  اول)، انتخاب‌هایی که قبلاً کرده بودی سر جاشونن و تنظیمات هر قابلیت
  هم توی همون صفحهٔ کنترل‌پنل میاد.
- **دکمهٔ «برگشت» بالای گفتگوهای پیامک حذف شد** — اون دکمهٔ نوشتاری
  که نسخهٔ ۱.۴.۹ بالای گفتگو گذاشته بود، برداشته شد. دکمهٔ برگشت
  گوشی مثل قبل کار می‌کنه و از گفتگو برمی‌گرده به فهرست پیام‌ها.

## 1.4.10 — 2026-12-06

- **صفحهٔ پیام‌ها سریع شد و گوشی کمتر داغ می‌کند** — وقتی یه گفتگو رو باز
  می‌کردی، صفحه خالی می‌موند و پیام‌ها گاهی تا یه دقیقه بعد می‌اومدن.
  دلیلش این بود که صفحهٔ پیام‌ها با هر تغییر کوچیکی کل گفتگو رو از اول
  بارگذاری می‌کرد و علامت «خوانده شد»ای که خودش می‌زد، دوباره همون
  بارگذاری رو راه می‌انداخت؛ چند بار پشت سر هم. حالا تغییرات با هم جمع
  می‌شن و یه بار بارگذاری می‌شن، تا وقتی بارگذاری تموم نشده یه نشونهٔ
  «در حال بارگذاری» می‌بینی، و بارگذاری تکراری دیگه انجام نمی‌شه. همون
  تکرار بی‌خودی بود که موقع کار با پیام‌ها گوشی رو داغ می‌کرد (و آیفون
  رو هم کمی گرم می‌کرد)؛ اونم برطرف شد.
- **نوار نوشتن پیام دیگه زیر دکمه‌های گوشی نمی‌ره** — توی صفحهٔ گفتگو،
  ردیف نوشتن و دکمهٔ فرستادن زیر دکمه‌های پایین اندروید (برگشت و خانه)
  می‌افتاد و نصفش دیده نمی‌شد. برنامه حالا فاصلهٔ دکمه‌ها و بالای صفحه
  رو خودش رعایت می‌کنه؛ توی همهٔ صفحه‌ها: پیام‌ها، صفحهٔ اصلی، تماس‌ها،
  مخاطب‌ها و ویرایش مخاطب.
- **مکث اول مکالمه کوتاه‌تر شد** — وقتی با آیفون جواب می‌دادی، حدود
  یه ثانیهٔ اول صدا قطع بود. صدای تماس از دو مسیر باز می‌شه (صدای
  طرف مقابل و صدای تو) و این دو تا پشت سر هم باز می‌شدن؛ حالا هم‌زمان
  باز می‌شن تا مکث اول مکالمه کمتر بشه.
- **قطع کردن تماس با یه بار زدن** — روی آیفون گاهی باید دوبار قطع
  می‌کردی: بار اول تماس قطع نمی‌شد و دوباره روی صفحه می‌اومد. دلیلش
  این بود که آیفون به‌محض قطع کردن، از روی فهرست تماس‌های گوشی
  اندروید نتیجه می‌گرفت تماس تموم شده و دیگه پیگیرش نمی‌شد، در حالی
  که اون فهرست تماسِ در حال قطع شدن رو نشون نمی‌ده. حالا آیفون تا
  چند ثانیه بعد از قطع کردن پیگیر می‌مونه و اگه تماس هنوز زنده باشه،
  خودش دوباره قطعش می‌کنه — لازم نیست بار دوم بزنی.

## 1.4.9 — 2026-12-05

- **دکمهٔ برگشت در گفتگوهای پیامک** — توی صفحهٔ گفتگو هیچ دکمهٔ برگشتی
  نبود و دکمهٔ برگشت گوشی هم از گفتگو مستقیم می‌رفت به صفحهٔ اصلی برنامه.
  دلیلش این بود که فهرست گفتگوها و خود گفتگو هر دو یک صفحه بودن و روی هم
  سوار نمی‌شدن. حالا بالای هر گفتگو دکمهٔ «برگشت» هست و دکمهٔ برگشت گوشی
  هم از گفتگو برمی‌گرده به فهرست پیام‌ها، همون‌طور که انتظار می‌ره.
- **ظاهر تازه به سبک گوگل مسیج (Google Messages)** — کل برنامهٔ اندروید
  (صفحهٔ اصلی، تابلوی کنترل، پیامک‌ها، تماس‌ها و مخاطب‌ها) با زبان طراحی
  تازه بازطراحی شد: رنگ‌های آبی و خاکستری ملایم، گوشه‌های گردتر و دکمه‌های
  کپسولی، فهرست گفتگوها با دایره‌های رنگیِ حرف اول اسم، و حباب‌های پیام به
  سبک گوگل مسیج (پیام ارسالی آبی کم‌رنگ). برنامهٔ گوشی دوم هم همین رنگ‌ها
  رو گرفت. مثل قبل، روشن و تاریک بودن برنامه خودکار با تنظیم گوشی عوض
  می‌شه و هیچ رفتار و امکانی تغییر نکرده؛ فقط ظاهر عوض شده.

## 1.4.8 — 2026-12-04

- **Fixed iPhone → Android file sends failing with "(io)" on a shared
  Wi-Fi** — the Android side chose the address it advertises for the
  file channel by taking the first `wlan`/`ap`/`swlan` interface the OS
  happened to enumerate. On phones where a hotspot or secondary
  interface (its own subnet) enumerates before the Wi-Fi station
  interface, the phone bound its listener to that address and
  advertised it: the iPhone then tried to dial an address its packets
  can never reach, its connect failed, and the phone showed the
  relayed "io". Android → iPhone sends were unaffected (the iPhone
  advertises its Wi-Fi address first), which made the failure look
  one-directional. The Android apps now rank interfaces by role —
  Wi-Fi station first, hotspot second, anything else last — the same
  order the iPhone already used, so the advertised address is the one
  the peer can actually reach. No protocol change; the address is
  still chosen fresh at every accept.

## 1.4.7 — 2026-12-04

- **Received files are now somewhere you can see them** — a completed
  transfer used to end in each app's private folder: the iPhone kept
  received files in its app sandbox (never in Photos, never in Files, the
  Link tab listed only their names) and the Android apps kept them in the
  app-specific folder no gallery or file manager shows. The transfer
  itself worked; the files were just invisible. Now, when a receive
  finishes: on the iPhone, photos and videos are saved to the Photos
  library (iOS asks for add-only permission the first time) and every
  file is copied to the app's Documents folder, which the Files app
  shows; the received list in the Link tab opens a share sheet per file.
  On Android, photos and videos are published to the gallery
  (Pictures/Pol, Movies/Pol) and other files to Downloads (Download/Pol)
  through MediaStore, and the "Received." note says where they went.
  The private folder stays as the resume store, and publishing is
  best-effort — a denied permission never loses a file.
- **The Files section no longer cries "(older build)" after a link
  flap** — when the link dropped and recovered on the same connection,
  the iPhone forgot the phone's extension caps (they are re-learned from
  status messages) while the phone, seeing an unchanged status, did not
  re-send one — so the section could claim the phone was too old and
  refuse to send until some unrelated status change. The iPhone now
  re-applies the last status' caps as soon as the link is back.

## 1.4.6 — 2026-12-04

- **Find my phone and the far-away alert are one panel switch now** — the
  two switches became a single "Find & left-behind alerts" switch. Its
  settings — the row under its switch on the iPhone, the two part-switches
  right under it on Android — are where each part is chosen: ringing the
  phone to find it, and the note when the link stays down, each keeps its
  own on/off choice, and the far-away wait keeps its minutes. Nothing is
  reset by the merge: a phone that had either switch on finds the combined
  switch on with the same choices inside, and switching the combined one
  off and on brings the parts back as they were. The panel has one switch
  fewer; Demo is still first.

## 1.4.5 — 2026-12-04

- **Settings live under their switch** — the iPhone control panel no longer
  gathers the settings of whichever features are on into one “Feature
  settings” section at the bottom of the panel. While a feature's switch is
  on, a Settings row sits directly under that switch and opens that
  feature's own settings page (battery alerts, far-away alert, night rule,
  SIM ringtones, quick replies, update check). The settings themselves are
  unchanged — same values, same defaults — only where they are reached from.
- **Call-audio methods moved into the panel** — the “Call audio on” picker
  and the two voice-method pickers are settings of the Call-audio methods
  feature, so they no longer sit in the Link tab's Call audio section: they
  are on that feature's settings page, under its switch in the control
  panel. The Link tab keeps the quick and status surfaces — the phone and
  antenna status, the phone tools, file sending, the audio helper's status,
  and the post-call feedback questions, which belong to the call that just
  ended and stay where the call happened.

## 1.4.4 — 2026-12-04

- **Carrier codes: which ones work where, said on the card** — the Phone
  tools card on the iPhone now says it in its footer, next to the cost
  warning it already had: codes that answer right away, like a balance
  check, work here; menu codes that ask you to reply must be dialed on the
  Android phone itself. The Android client's carrier-code screen says the
  same at the top, in both languages. A menu code sent from an app is
  refused by some carriers, and Android gives an app no way to answer a
  live USSD menu — so the card now sets that expectation before the code
  is sent, not after it fails.
- **A Done button above the keyboard** — the carrier-code field's keyboard
  had no way to put it away. The whole Link tab (the carrier-code field
  and the VPN-bypass site field) and the Quick replies editor now carry
  the same “Done” button above the keyboard that the contact and message
  forms already had, and tapping Send on a carrier code puts the keyboard
  away too.

## 1.4.3 — 2026-12-04

- **Home-screen widget removed** — the widget added in 1.4.0 is gone again.
  It read its facts from an app group, and an app group only comes with a
  paid Apple Developer signing; with the free-account sideload signing Pol
  is installed with, the entitlement is dropped, so the widget could only
  ever show its "Open Pol to pair" placeholder. Rather than keep a widget
  that cannot work on the owner's phone, the extension, its app-side bridge
  and the shared store are removed, and the app group goes with them. The
  Lock Screen Live Activity — which shows the same facts (the Android
  phone's carriers, battery and link) through ActivityKit and never needed
  the group — is unchanged.

## 1.4.2 — 2026-12-04

- **Update check** — a new panel switch («بررسی به‌روزرسانی»), off until switched
  on, at the end of the panel on both apps. While it is on, an app asks GitHub
  at most once a day when opened — and whenever the owner taps «بررسی کن» on the
  feature's settings page — whether a newer Pol has been published, reading the
  repo's latest published release. If one has, the app only *says* so: «نسخه
  تازه اومده» under the panel's version line and on the settings page, with a
  link to that version's release page. A manual check that finds nothing newer
  confirms «به‌روزی»; one that cannot get through says «بررسی نشد»; a failed
  automatic check stays silent. Nothing is downloaded or installed — getting
  the new version stays the owner's usual way. This is Pol's one deliberate use
  of the internet, and the switch off means no request is ever made: Pol is
  offline by design, and this check is the single gated exception. The version
  comparison (numeric, multi-digit safe) and the once-a-day gate are pure and
  unit-tested in both cores, in the same shape, so the two panels always agree.
  The check runs on the hub and on the iPhone; the Android client shows the
  switch like every other and carries its label, but performs no check itself
  (it has no internet permission, by design).

## 1.4.1 — 2026-12-03

- **Widget fix** — the home-screen widget added in 1.4.0 never rendered: on
  iOS 17 and later a widget that has not adopted the container-background API
  is replaced by the system's "Please adopt containerBackground API"
  placeholder. The widget's entry view now provides the system background
  through that API (the same colour through the ordinary background modifier
  on iOS 16), so its battery, SIM and link facts — and its not-paired
  placeholder — show as intended.
- **Version in the panel** — both apps now show their own version
  ("Pol 1.4.1") in small, quiet type at the very bottom of the control
  panel, as the owner asked.

## 1.4.0 — 2026-12-03

The owner approved all six («همشو»): five new panel switches — **Battery alerts**,
**Far-away alert**, **Night rule**, **SIM ringtones**, **Quick replies**, all off until
switched on, Demo still first — and a home-screen widget. A feature's own settings
(thresholds, times, tones, texts) live on the iPhone, offered in the panel while its
switch is on; only the switches travel to the Android phone.

- **Battery alerts** — the iPhone watches the Android phone's battery in the status
  updates it already receives (no Android change was needed) and posts one
  notification when the battery crosses the owner's low line (20% at first,
  adjustable 5–50%) and one when a charge reaches 100%. Once per crossing: the low
  alert re-arms only after the battery has charged back above the line plus a small
  margin, so a battery hovering at the line stays quiet.
- **SIM ringtones** — a tone per SIM, chosen on the iPhone. What iOS actually
  allows: CallKit plays ONE sound for all of an app's incoming calls — the
  `ringtoneSound` of its provider configuration, naming a file inside the app
  bundle. Pol therefore points that one setting at the arriving call's SIM tone
  just before the call is reported, and back to the iPhone's own ringtone for SIMs
  without a tone. The tones are five of Pol's own bundled sounds (an app cannot
  use the owner's own ringtone library); if two calls ring at the same time, the
  last one's tone is the one that plays.
- **Far-away alert** — if the link drops while it was up (and the drop was not
  asked for — unpairing never counts), one notification is scheduled the owner's
  grace minutes later (3 at first, adjustable 1–30) and cancelled if the link
  returns, so the link's own brief rebuilds stay silent. The honest limit, also
  written on its settings page: the Android phone switched off at home looks
  exactly like leaving it behind, so the note only says you *may* be leaving
  it behind.
- **Night rule** — 23:00–07:00 at first, editable. In the window, calls from
  non-Favourites do not ring on the iPhone. CallKit has no silent ring, so such a
  call is not reported to CallKit at all: it keeps ringing on the Android phone
  (where it can be answered), a passive note is posted on the iPhone, and if it
  goes unanswered it lands in Recents through the normal sync, its missed-call
  note staying silent too. The approximation, stated plainly: a silenced call
  cannot be answered from the iPhone — only on the Android phone, or by calling
  back. Favourites ring exactly as always, and a call already ringing when the
  window starts keeps ringing.
- **Quick replies** — an editable list of ready texts (his three to start:
  «الان خودم زنگ می‌زنم»، «در جلسه‌ام، بعداً تماس می‌گیرم»، «لطفاً پیامک بدید»). While a call rings, the
  iPhone's call screen gains a Message button: choosing a text sends the new
  `call.respond` — the Android phone ends the call and texts the caller from the
  SIM the call arrived on (the same send its respond-via-message uses), and
  refuses while the switch is off. Declining from the system call screen instead
  posts a notification whose buttons are the first three replies; tapping one
  texts the caller through the normal send path (that call is already declined).
- **Home-screen widget** — small and medium: the Android phone's name, battery
  with a gauge, link state, and its SIMs (carrier, signal, network label), in
  Persian, following the system light/dark. The app writes the same state the
  Live Activity renders into the shared app group (`group.app.pol.ios`) whenever
  it changes; the widget reads it there, and with the link down it keeps the last
  facts, marked not-linked with their time. This needed one entitlement change:
  the app's default entitlements now carry that single app group (the paid-team
  file carries it too). A build signed with no entitlements at all — the local
  script's last-resort fallback — has no shared container, and its widget shows
  the placeholder instead.

## 1.3.1 — 2026-12-03

- **"Add to Contacts" wherever a number is not saved yet** — the owner long-pressed a
  recent call from an unsaved number and found no way to save it («توی این صفحه چجوری
  شماره به کانتکت اضافه کنم»). The Recents menu for such a number now offers **Add to
  Contacts**, and so do the conversation list and an open conversation's menu, the
  keypad's typed number, and a number inside a message. It asks **Create New Contact**
  (the new-contact form opens with the number filled in and the name ready to type) or
  **Add to Existing Contact** (pick the contact; its editor opens with the number
  added as a new row). Saving writes to the Android phone through the same
  `contact.add` / `contact.update` as any other edit, so the number is saved
  everywhere at once. A number that already belongs to a contact shows no such item.

## 1.3.0 — 2026-12-03

- **The compact island is the old one again** — after the dual-SIM rows of 1.2.3–1.2.6
  the owner's final word was «بساز همون قبلی رو» (build the previous one): the small
  pill once more shows the antenna icon, the featured (default) SIM's signal bars and
  its live network label, and the battery — the pre-1.2.3 presentation he calls
  prettier. The Lock Screen card and the expanded island are unchanged and still
  list both SIMs in full.
- **Contacts are two-way everywhere: create, edit, delete and block on either phone** —
  the owner asked for all of it («همه چی، ساخت و ویرایش، توی هر کدوم انجام بشه توی اون یکی
  هم اعمال بشه، مثل بلاک کردن کانتکت»). Creating and editing from the iPhone already
  wrote through to the Android phone; this release completes the set and makes every
  screen able to do every part of it:
  - **Delete from the iPhone** — the contact editor gains a Delete button (with a
    confirmation); the new `contact.delete` message removes the contact from the
    Android phone's contacts altogether, and an open contact page closes itself when
    its contact disappears.
  - **Pol's own Contacts screen on the Android phone can now edit** — until now it
    only read. It gains a New contact button, a per-contact menu (call, text, edit,
    block / unblock, delete) and its own editor for the name and numbers; blocked
    contacts are marked in its list. The Android client app's contacts list marks
    blocked contacts too (it could already create, edit and block).
  - **Blocked contacts are marked on the iPhone** — a red no-entry sign in the
    contacts list and Favourites, and a Blocked label on the contact page (blocking
    itself already wrote Android's own block list from either phone).
  - **Changes made anywhere arrive everywhere** — the Android phone now watches its
    contacts store and block list: a create, edit, delete or block made in any other
    contacts app (or in Pol's own screens) is pushed to the connected clients within
    a couple of seconds, instead of waiting for their next sync.
  - **Numbers are stored the way the SMS composer cleans them** — a number typed on
    any phone (Persian or Arabic digits, spaces, dashes) is stored in the same
    cleaned form on the Android phone.
  - If the Android phone has not been given permission to edit contacts, a write
    from a client is refused with the reason in Persian («روی گوشی اندروید به پُل اجازه
    ویرایش مخاطب‌ها رو بده»), and Pol's Contacts screen on that phone offers the
    permission itself.

## 1.2.6 — 2026-12-03

- **The Dynamic Island shows the network labels again** — 1.2.5 narrowed the pill by
  dropping the two SIMs' network labels; the owner wants them shown («نوشته های lte یا ۳g
  یا ۴g هم باشه»), so each SIM once again sits in the compact island beside the other
  with its bars and its label, as in 1.2.4, keeping only 1.2.5's tightened spacing. The
  label is whatever network that SIM is on at the time — 5G, LTE, 3G — read live from
  the Android phone, never a fixed string; the pill is wider again, and that trade is
  his call. iPhone only; the Android apps carry no change beyond the shared version
  number.

## 1.2.5 — 2026-12-03

- **The Dynamic Island pill is as tight as iOS allows** — 1.2.4's side-by-side SIMs kept
  their network labels, and the owner found the pill stretched, the battery far from the
  SIMs («نوار ابزار کشیده شده»). The two labels were about half the leading side's width,
  and every point of content width is a point of pill width, so the compact island now
  shows the two signal meters alone, side by side with a clear gap between them; the
  network labels still appear on the Lock Screen card and in the expanded island. The
  distance that remains is the camera housing between the island's two regions and the
  system's minimum pill width — no app can narrow those. iPhone only; the Android apps
  carry no change beyond the shared version number.

## 1.2.4 — 2026-12-03

- **The Dynamic Island shows both SIMs side by side** — 1.2.3 put a dual-SIM phone's two
  SIMs in the compact island one above the other; the owner asked for them in one row, so
  the two now sit beside each other, each with its signal bars and network label, and the
  separate antenna icon makes room for them (it still shows beside a single SIM, and
  returns beside the featured SIM while the link is down). The Lock Screen card and the
  expanded island are unchanged. iPhone only; the Android apps carry no change beyond the
  shared version number.

## 1.2.3 — 2026-12-03

- **Fix: the far end heard the iPhone's voice twice** — on phones whose audio chip has no
  microphone key of its own (a Unisoc phone like the Realme C51 is one), a bridged call left
  the Android phone's own microphone open: the phone lies next to its owner, its mic heard
  him in the room and fed his voice into the call a second time, a beat behind the injected
  one. The automatic mic handling now uses Android's own mic mute on those phones too —
  only where the phone's audio class is known to keep the injected voice under that mute,
  and still watched by the in-call uplink check, which undoes the mute (and remembers) if
  the far end ever stops hearing the iPhone. Android hub only; the iPhone app carries no
  change beyond the version.
- **The hub stays silent while a call rings on the iPhone** — an incoming call that a connected
  client is ringing for no longer also rings out loud on the Android phone itself: its ringtone
  volume is held at zero for exactly the ring's duration and the user's level comes back the
  moment the ring ends (answered on either phone, declined, or the client disconnected — then
  the phone rings again so the call is not missed). A call no client is connected for rings on
  the phone exactly as before. Together with the bridged-call mic mute above and the call volume
  already held at its minimum during bridged calls, the hub now adds no sound of its own to a
  bridged call: the only voice the far end hears is the client's.
- **Fix (iPhone): the SIM chooser now covers every call start** — 1.2.2's chooser missed the
  Favourites rows in Contacts: tapping one dialled at once on the SIM last used with the number.
  A favourite's tap now asks which SIM first, like the contact page and Recents already did.
  The same audit closed the remaining silent starts: a number tapped inside a message (its
  action sheet and its long-press menu) offers the SIMs inline, and an external dial request
  confirmed in its alert is followed by the chooser. Screens with their own SIM picker — the
  keypad, a message thread, the composer — already dialled on the SIM chosen there and are
  unchanged, as is single-SIM behaviour everywhere (calls dial at once, as before).
- **Fix (iPhone): the status card shows both SIMs everywhere it shows any** — the Dynamic
  Island's compact view featured only the default SIM (one signal meter and one network
  label, «یه آنتن نشون میده دوتا نیست»), and the expanded island's leading region did the
  same, which during a call left the second SIM nowhere on the island. The compact view now
  stacks both SIMs' bars and network labels, and the expanded leading region lists every
  SIM; the Lock Screen card and the expanded bottom already listed both and are unchanged.
  The data was never the gap: the hub reports every SIM's signal and the activity's state
  carried both all along — only these two views picked one. (The island's minimal view still
  shows just the battery icon; it has no room for more.)

## 1.2.2 — 2026-12-01

- **New (iPhone): choose which SIM carries a call as you place it** — on a phone with two
  SIMs, the call button on a contact and tapping (or long-pressing) a Recent no longer
  dials at once: a chooser asks which SIM the call should go out on, naming each SIM the
  way the SIM-labels feature names it, with a «پیش‌فرض» (Default) choice that sends no
  preference at all and lets the Android phone use its own default, exactly as calls went
  out before. The keypad's and the message views' existing SIM picker gains the same
  Default entry. With one SIM nothing changes — calls dial at once, as always. The SIM a
  call went out on already showed on the call screen and shows the chosen one now. iPhone
  app only; the Android phone already understood a per-call SIM.
- **Fix (iPhone): two Live Activities for the same phone could stack on the Lock
  Screen** — when the link dropped, the activity was ended at once but left on screen
  for a few minutes with its final "out of reach" state; when the link returned inside
  those minutes (a flap, which this link has), a fresh activity started next to it, and
  the Lock Screen showed the stale card (an old battery reading and all) above the live
  one. The link-down end is now flap-tolerant: the final state is shown on the same
  activity and the activity is only ended if the link stays down, so a returning link
  revives the one card instead of minting a second. Ends already in flight are never
  adopted back as the live activity, and a final-state card left by a previous process
  is cleaned up on the next refresh instead of waiting for a link that may not come.

## 1.2.1 — 2026-12-01

- **New: the Android phone gets its own Calls and Contacts screens, next to the inbox** — a
  «تماس‌ها» card on the hub home opens the phone's call history (name or number, incoming /
  outgoing / missed — missed calls in the alarm colour — with the time, the call's length and
  the SIM it used), and a «مخاطب‌ها» card opens the phone's contacts with the same name/number
  search the SMS composer uses. Tapping a call or a contact offers «تماس» and «پیامک»: calling
  back goes through the hub's own dial path and, on a two-SIM phone, asks which SIM to call
  from first (named with the owner's SIM labels, starting from the voice-default SIM); texting
  opens the number's conversation in the inbox, or the composer when there is none yet. The
  call list follows the log live, like the inbox follows the message store. Reading only —
  nothing is written to the call log or the contacts. Hub app only.

## 1.1.5 — 2026-12-01

- **New: start a brand-new text from Pol's inbox on the Android phone** — the conversation
  list gains a «پیامک جدید» button opening a composer: type the number (Persian digits and
  separators are fine) or pick it from the contacts with a name/number search, write the
  message, and — on a two-SIM phone — choose which SIM sends it, starting from the phone's
  default SMS SIM and named the way the SIM-labels feature names them. The text is sent
  through the same path as every other text (and stored, as the SMS app's own sends are),
  then the conversation it belongs to opens. sms:/smsto: links from other apps now land in
  this composer too, prefilled, instead of the main screen. Hub app only.

## 1.1.4 — 2026-12-01

- **Fix: loading the phone's existing texts "from zero" stormed notifications and froze
  the phone** — when the bridge caught up over the stored backlog (hundreds of old texts),
  each one that passed the poll was treated as new and raised its notification, until the
  drain finished; on a phone with 500+ stored texts that was a minutes-long storm. A text
  may now notify only when it is genuinely new: it must have landed in the store after a
  baseline snapshot taken when the link service (re)starts, and its own timestamp must be
  close to now. Everything else — history loads, catch-up after the process was killed,
  replays — is forwarded and synced silently, exactly as before, just without the alert.
  The 1.1.3 protections (durable watermarks, cancel-on-read) are unchanged. Hub app only.

## 1.1.3 — 2026-12-01

- **New: Pol has its own inbox on the Android phone** — a «پیامک‌ها» card on the home screen
  opens the conversation list (contact name or number, latest text, time, unread badge) and
  each conversation's messages, all read from the phone's message store. Opening a
  conversation marks it read there, so the iPhone's unread badge clears through the usual
  read-sync; the reply box sends through the same path as every other text (on the SIM the
  conversation last used) and the sent text is stored as before. The incoming-text
  notification now opens its conversation directly, and reading a conversation there drops
  its notification. The inbox also works while another app holds the SMS role (reading and
  sending only), so nothing about declining the role changes.
- **Fix: a dismissed text notification came back** — the "already pushed" watermark for
  incoming texts was written with an asynchronous prefs flush, and this phone's maker kills
  the app process aggressively enough that the write was sometimes lost; the restart then
  re-pushed old texts, re-posting their notifications (and re-forwarding them to the
  iPhone). The watermark is now written synchronously and advanced before a text is handed
  out, posting a notification is additionally guarded by a durable per-conversation
  "already notified" mark, and a conversation that becomes fully read — on either phone —
  now has its Android notification cancelled by the unread-mirror path. Hub app only;
  nothing else changes.

## 1.1.2 — 2026-12-01

- **Fix: Pol did not recognise that it already WAS the SMS app** — the "am I the default?"
  check trusted only `Telephony.Sms.getDefaultSmsPackage()`, which returns null on the
  owner's Realme (ColorOS, Android 15) even while Pol holds the SMS role: the system granted
  the role (the 1.1.1 request completed with RESULT_OK and RoleManager reports the role
  held), yet the home-screen banner stayed, the setup step never completed, incoming texts
  got no Android notification from Pol, and texts sent from the iPhone were not stored as
  sent. The check now asks RoleManager first (Android 10+) and falls back to the Telephony
  package check only when RoleManager cannot answer. The problem report's Setup section now
  shows both answers side by side. Hub app only; nothing else changes.

## 1.1.1 — 2026-12-01

- **Fix: the "Make Pol the SMS app" button did nothing** — the manifest declaration of the
  respond-via-message service was missing the `SEND_RESPOND_VIA_MESSAGE` permission attribute,
  so Pol did not qualify for the SMS role and Android's role screen closed itself instantly
  without showing anything (the dialer role, fully declared, worked on the same phone). The
  attribute is in place now, so the system's ask appears as it should. The ask is also no
  longer silent when something goes wrong: the attempt and its result are logged, a message
  is shown if the system screen cannot open, and the problem report gains an "SMS role"
  section (Telephony's answer, RoleManager's answer, and the last request's fate). Hub app
  only; nothing else changes.

## 1.1.0 — 2026-12-01

- **Pol can now be the Android phone's default SMS app** — a banner on the hub's home screen (and a
  step in the setup guide) asks Android for the SMS role, with the owner's tap; nothing is taken
  silently. As the default app, Pol itself receives every incoming text (SMS_DELIVER), stores it in
  the system message store, posts the Android notification and forwards it over the bridge exactly
  as before — including the wake behaviour — and texts sent from the other phone are stored as sent
  by Pol itself. Read state, threads and replies keep working as they did, and the Fossify /
  Google-Messages detour is gone: while another app holds the role, everything works exactly as in
  1.0.6, and the helper's OP_WRITE_SMS path is untouched. MMS stays out of scope (the role's
  WAP-push receiver is a log-only stub).
- **Four new panel switches, all off by default** (the panel now has twelve; Demo is still first):
  *One-time code copy* — a code in an incoming text gets a one-tap Copy button in the iPhone's
  conversation and in its notification, and is highlighted in the thread; while the switch is off a
  code is just text. *SIM names* — give each SIM your own name on the Android phone (همراه اول,
  ایرانسل, …); the names ride in the status only while the switch is on and show everywhere the
  carrier name did, on both phones. *Link health* — a read-only card on the hub's home screen fed by
  the 1.0.6 liveness machinery: connected/checking, how long since the other phone was last heard
  from, how many times the link dropped today and when the last drop was. *Renewal reminder* (iPhone)
  — a local notification scheduled for the day before the free signature expires (day 6), plus a
  warning in the Renewal section on the last day, so the install is refreshed from a computer in time.
- **Interactive Persian guide site** — a new step-by-step guide (install on Android and iPhone,
  pairing, the default-SMS step, every panel switch, troubleshooting, privacy) under `docs/guide/`,
  linked from the documentation home and the Persian guide.
- conscrypt 2.9.0 → 2.10.0 (Dependabot, CVE-2026-132784).
- CI and Docs: the macOS jobs now run on Intel runners (the arm pool left them queued/cancelled);
  the Swift reference's hosting base path is `pol/swift` (was a leftover `tether/swift`).

## 1.0.6 — 2026-11-30

- **Fix: the link could be dead for minutes while both phones showed "connected"** —
  a session whose channel died without an error on either side (a half-open session)
  was trusted until a 15-minute idle rule noticed: calls did not ring, texts waited,
  and bridged calls ran with the downlink counted as sent into the dead channel and
  zero uplink, until something unrelated rebuilt the session. Both sides now check
  that a session still answers: the Android phone wakes a client that has been
  silent for 90 s and closes the session if the wake goes unanswered (a sleeping
  client that answers is checked less and less often, up to the old 15 minutes);
  the iPhone probes a session that has been silent for a minute and rebuilds it
  when the probe is not answered; a bridged call with no frame in either direction
  for a minute closes its session so the call re-bridges on the relink instead of
  playing into the void. "Connected" — in the app and in the notification — now
  means the session is inside that liveness check, and a silent one shows as
  "checking" instead. A call that was announced into a dead session is announced
  again on the new one, so a still-ringing call rings after the relink. The L2CAP
  listener is supervised now: when it fails it is reopened with a backoff until
  it is back, instead of one reopen attempt whose own failure left no listener
  at all. And the call figures now count the uplink end to end — captured,
  encoded and sent on the iPhone; received, and dropped per reason (unparseable,
  wrong codec, sequence, decode, wrong client, before the audio path opened) on
  the Android phone — so a one-way call's report says where the voice stopped.

- **Fix: the Lock Screen Live Activity kept showing a finished call** —
  after hanging up, the iPhone closed its own call screen, but the activity
  could go on showing the call (and, after a link drop, showed it next to
  "Out of reach"), and turning the Live Activity switch off did not remove
  it. Three gaps, all closed: a call the Android phone no longer lists is
  now dropped from the activity's state too when a call list arrives (the
  list already settled CallKit; it settles the activity now as well), and
  the app reconciles the activity whenever it comes to the front; the
  "out of reach" final state no longer carries a call line; and the app
  now keeps track of *every* activity it has running — each refresh adopts
  the one a previous launch left behind and ends any duplicates, and the
  switch-off and unpair paths end all of them, not just the one the
  current launch started. A call line also expires on its own a few
  minutes after the last update instead of posing as live.

## 1.0.4 — 2026-11-30

- **Fix: hanging up on the iPhone did not end the call on the Android phone.**
  The Android phone's telephony stack can lose a live call's record and
  re-create it a moment later with fresh details; the still-running call then
  had a new id on the Android phone, every hang-up from the iPhone was
  addressed to the old id and missed ("no such call" in the log), and the
  re-created call was even announced back to the iPhone as a new incoming
  call. The Android phone now reconciles a re-discovered call with the line
  it already knows before announcing it, so the call keeps its id; an end or
  reject from a client is now always answered with the current call list;
  and an end addressed to a call that ended here still reaches the one live
  call on the same line. The Android client got the matching hang-up rules
  (a hung-up call is recognised by its number under a new id, and a call list
  settles its hang-up guard).

## 1.0.3 — 2026-11-30

- **Control panel: Demo mode is the first switch now** (the owner's standing
  order). The other switches keep their order after it, and every switch is
  still off by default.
- **Fix: Recents showed nothing for callers who are not saved contacts** —
  no name and no number, only the call icon, SIM, duration and time. Some
  Android builds report an empty saved name for an unknown caller, and that
  empty name hid the number behind it on the receiving side. An unknown
  caller now shows their number in Recents, on the iPhone and in the Android
  client; saved contacts still show their name.

## 1.0.2 — 2026-11-29

- **Fix: the app still closed at once on opening — the real cause, found from
  the `Pol-crash.txt` file the previous build recorded.** When the link
  service started, it registered a broadcast listener the old way, without
  the export flag Android 14 and later require; the system refused it and
  the service (and with it the app) went down on every start. All broadcast
  listeners in the app and the client now register with the flag. Nothing
  else changes.

## 1.0.1 — 2026-11-29

- **Fix: the app closed at once on a fresh install** (it could not be opened
  at all on a phone whose language is Persian). The Persian app name still
  said "Phone"; it now says Pol in every language. The startup steps that
  only run on a fresh install (the setup guide's first check, applying the
  control-panel state when the link service starts, building the first
  screen) can no longer take the app down with them: a failure there is
  written to `Pol-crash.txt` in the Download folder and the app opens
  anyway, and any crash anywhere in the app is recorded in that file too —
  it is also attached to the problem report.

## 1.0.0 — 2026-11-29

- **Pol (پل) 1.0.0 — the first release under our own name.** The app is now
  called Pol on both phones, with a new bridge icon and new app ids
  (`app.pol.android`, `app.pol.client`, `app.pol.ios`). Because the identity
  is new, this one installs fresh: uninstall the old app, install Pol and
  pair the phones once more. Updates after this install in place as usual.
- Everything else is unchanged from the previous release: bridged calls,
  texts and contacts; the control panel whose switches are all off until you
  turn them on (internet sharing, carrier codes, find my phone, ringer mode,
  Wi-Fi file transfer, Live Activity, demo mode, call-audio choices); the
  automatic light/dark theme; read marks that stay in step between the
  phones; and the fixed signing key, so this build and every later one carry
  the same signature.
