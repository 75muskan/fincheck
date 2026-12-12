# 💳 FinCheck — AI-Powered Financial Document Analyzer

**FinCheck** ek AI-driven financial literacy aur risk-analysis tool hai jo complex financial aur legal documents (jaise loan agreements, credit card terms, aur insurance policies) ko simple aur actionable insights mein badalta hai.

> Built as a rapid MVP using **Google AI Studio (Gemini)** to solve real-world financial jargon challenges for everyday users.

---

## 🎯 Problem Statement
Financial documents aksar lambe hote hain aur unmein complex legal jargon, hidden fees, aur strict penalty clauses hote hain. Zyadatar users risks ko poori tarah samjhe bina agreements sign kar lete hain, jisse unexpected charges ya financial traps ka samna karna padta hai.

---

## 💡 The Solution
**FinCheck** users ko financial documents upload ya paste karne ki suvidha deta hai aur unhe turant teen clear sections mein breakdown karke dikhata hai:
* **📝 3-Line Crisp Summary:** Document ka main purpose plain aur jargon-free bhasha mein.
* **🚩 Red Flags (Risks & Hidden Clauses):** High penalties, hidden charges, auto-renewal traps, ya unfavorable terms highlight karta hai.
* **✅ Green Flags (Benefits & Safe Terms):** User-friendly clauses, waivers, aur positive financial terms dikhata hai.

---

## 📱 App Preview

| Upload / Input Screen | Risk & Summary Analysis | Red & Green Flags |
| :---: | :---: | :---: |
| <img src="fincheck_img/upload.png" width="220"/> | <img src="fincheck_img/summary.png" width="220"/> | <img src="fincheck_img/flags.png" width="220"/> |

*(Note: `fincheck_img` folder mein apni actual screenshots ke exact filenames yahan update karein)*

---

## ✨ Key Features
* **Instant Document Analysis:** Financial PDFs ya text upload/paste karke kuch hi seconds mein structured insights paayein.
* **Actionable Risk Categorization:** Risks (**Red Flags**) aur benefits (**Green Flags**) ka clear visual separation.
* **Multilingual Accessibility:** English, Hindi, aur Hinglish mein samajhne layak explanations taaki har user informed decision le sake.
* **Privacy-First Design:** Personal financial records ke liye data sensitivity aur privacy ko dhyan mein rakh kar banaya gaya.

---

## 🛠️ Tech Stack & Tools
* **AI Engine:** Google Gemini (via Google AI Studio)
* **Prompt Engineering:** Structured system instructions for consistent output formatting (3-Line Summary + Red/Green Flags)
* **Frontend / Prototyping:** Google AI Studio Web App / React *(apne exact exported stack ke hisaab se update karein)*
* **Configuration:** Environment variables via `.env.example`

---

## 🚀 How It Works (User Flow)
1. **Upload:** User koi financial document (jaise personal loan agreement) upload ya paste karta hai.
2. **Process:** Gemini model custom financial-risk system prompts ke zariye text ko analyze karta hai.
3. **Review:** Sign karne se pehle user ko **3-Line Summary**, **Red Flags**, aur **Green Flags** milte hain.

---

## 🔮 Future Roadmap (Product Vision)
Next iterations ke liye planned enhancements:
* [ ] **OCR & Image Upload:** Physical paper documents ke liye direct camera scan support.
* [ ] **PIN-Protected History:** Past document checks ko securely revisit karne ke liye local history vault.
* [ ] **Interactive Q&A Chat:** Follow-up sawaal poochne ki suvidha (jaise *"What happens if I miss one EMI?"*).
* [ ] **Comparison Mode:** Do loan ya credit card offers ka side-by-side comparison.

---

## ⚙️ Setup & Local Run
1. Repository clone karein:
   ```bash
   git clone [https://github.com/75muskan/fincheck.git](https://github.com/75muskan/fincheck.git)
   cd fincheck
