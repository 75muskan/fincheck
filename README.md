# 💳 FinCheck — AI-Powered Financial Document Analyzer

**FinCheck** is an AI-driven financial literacy and risk-analysis tool built to decode complex financial and legal documents (such as loan agreements, credit card terms, and insurance policies) into simple, actionable insights.

> Built as a rapid MVP using **Google AI Studio** and **Firebase AI Logic** to help everyday users understand financial jargon before signing agreements.

---

## 🎯 Problem Statement
Financial documents are often long and filled with complex legal jargon, hidden fees, and strict penalty clauses. Many users sign agreements without fully understanding the risks, leading to unexpected charges or unfavorable terms.

---

## 💡 The Solution
**FinCheck** lets users submit financial documents and breaks them down into three clear sections:
* **📝 3-Line Crisp Summary:** The core purpose of the document in plain, jargon-free language.
* **🚩 Red Flags (Risks & Hidden Clauses):** Highlights high penalties, hidden charges, auto-renewal traps, or unfavorable terms.
* **✅ Green Flags (Benefits & Safe Terms):** Points out user-friendly clauses, waivers, and positive financial terms.

---

## 📱 App Preview

| Upload / Input Screen | Risk & Summary Analysis | Red & Green Flags |
| :---: | :---: | :---: |
| <img src="fincheck_img/upload.png" width="220"/> | <img src="fincheck_img/summary.png" width="220"/> | <img src="fincheck_img/flags.png" width="220"/> |

*(Update the image filenames above to match the exact files inside `fincheck_img/`)*

---

## ✨ Key Features
* **Multimodal OCR & Document Input:** Analyze pasted/uploaded financial text or scanned/image documents quickly.
* **Actionable Risk Categorization:** Clear separation between risks (**Red Flags**) and benefits (**Green Flags**).
* **30-Day PIN-Protected History:** Local history vault protected with **PBKDF2** PIN hashing so users can revisit past checks securely.
* **Privacy-First Architecture:** Uses **Firebase AI Logic** with **App Check** and environment templates (`.env.example`) instead of exposing client-side API keys.

---

## 🛠️ Tech Stack & Tools
* **AI & Backend:** Google AI Studio, Google Gemini, and **Firebase AI Logic** (with **Firebase App Check**)
* **Security & Storage:** **PBKDF2** PIN protection for a 30-day local history flow
* **Prompt Engineering:** Structured system instructions for consistent output (**3-Line Summary**, **Red Flags**, and **Green Flags**)
* **Project & Config:** `.env.example`, `metadata.json`, and Android/Gradle project files (`app/`, `build.gradle.kts`)

---

## 🚀 How It Works (User Flow)
1. **Input / Scan:** The user provides or scans a financial document (such as a personal loan agreement or policy terms).
2. **Analyze:** The model evaluates the content using structured financial-risk instructions.
3. **Review & Revisit:** The user gets a **3-Line Summary**, **Red Flags**, and **Green Flags**, and can access saved checks in PIN-protected history.

---

## 🔮 Future Roadmap (Product Vision)
* [ ] **Interactive Q&A Chat:** Ask follow-up questions on a document (e.g., *"What happens if I miss one EMI?"*).
* [ ] **Comparison Mode:** Compare two loan or credit card offers side-by-side.
* [ ] **Broader Language Support:** Expanded localized explanations for everyday users.

---

## ⚙️ Setup & Local Run
1. Clone the repository:
   ```bash
   git clone [https://github.com/75muskan/fincheck.git](https://github.com/75muskan/fincheck.git)
   cd fincheck
