# JARVIS v4 – sagla ek thikani

## Navin features (kasa vaprayacha)
**Phone control (voice)**
- "Who messaged me?" / "Read my notifications" -> WhatsApp-sakat notifications vachto  *(Settings: Notification access ON)*
- "Reply to Rahul saying I'm coming" -> notification madhun reply pathavto
- Call yenar tevha "Rahul is calling you" boltoy *(Phone permission)*
- "Send SMS to Rahul saying ..." · "Read my SMS"
- "Pause / Next song / Volume up / Volume 50 percent / Mute"
- "Take a photo / selfie" · "Lock the phone" · "Take a screenshot" · "Go home / Go back" · "Power menu"  *(Phone control Accessibility ON)*
- "Silent mode" · "Do not disturb on" · "Brightness 50" · "Turn on Wi-Fi / Bluetooth" (panel ughdto, switch tumhi daba)

**Roj chya jivanat**
- "Good morning" -> weather + reminders + calendar + to-do bolto. Settings -> Morning briefing -> roj auto time set kara
- "What's on my calendar" · "Add meeting with Rahul tomorrow at 4 pm"
- "Note: buy milk" · "Add milk to shopping list" · "Read my shopping list"
- "I spent 200 on lunch" · "How much did I spend this month"
- "Remind me to drink water every 2 hours" · "Start pomodoro"
- Plan tab: Reminders, Notes, Lists, Expenses

**Shikne**
- Chat tab var personality nivda: Friend / Teacher / Coach / Funny / **English practice** / **Interview** / Translator
- "Word of the day" · "Quiz me" · "Switch to interview mode"

**Navin AI**
- Studio -> **Look**: camera kinva gallery photo -> "He kay ahe?" (kinva voice: "What is this?")
- Studio -> **Edit photo**: photo + instruction ("background beach kar")
- "Summarize my clipboard" · kuthlya pan app madhun **Share -> JARVIS** (text kinva photo)

**Bolnyacha anubhav**
- **Conversation mode**: uttar nantar JARVIS swata ekto, parat "Hello Jarvis" mhanaych nahi
- To bolat astana "Jarvis" mhantla ki thambto
- Settings -> Natural voice: ChatGPT sarkhi human voice (online, credit lagto)
- Battery 20/10/5% var swata sangto · Settings: new message aloud, headset button

**Convenience**
- Home-screen **widget** ("Talk to JARVIS") · Quick Settings **tile** · App lock (fingerprint/PIN)

## Update kasa karaycha
VS Code madhe junya files var he sagle files paste kara -> Commit -> Sync -> GitHub Actions madhun APK.

## Important
- Ha code compile karun pahilela nahi (Android SDK ithe nahi). Non-UI files real Android API sobat tapaslya, UI files fakt syntax var. Build error aala tar tyacha text paatva.
- Image/video/edit/natural voice/vision Pollinations key (`sk_…`) vaprtat. Credit sampla tar error dakhavto.
- Notification access, Phone control, DND, brightness sathi Settings madhe special permission dyavi lagte. Switch grey asel: App info -> ⋮ -> Allow restricted settings.
- WhatsApp var typing sathi junach "WhatsApp Helper" accessibility; baki phone control sathi navin "JARVIS Phone Control" (te kahi vachat nahi).
