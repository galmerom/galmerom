package com.galmerom.botbekalut.fixtures

/** Real analyst morning broadcast used as a renderer regression fixture (colors, RTL table, bidi, links). */
const val ANALYST_MORNING_SAMPLE_MARKDOWN = """
## 📰 חדשות האנליסט · 14.12, בוקר

### 🌏 קוריאה ו-KORU · סנטימנט: {ירוק}חיובי{/ירוק}

- **המדדים:** מדד KOSPI עלה {ירוק}⁦+1.3%⁩{/ירוק} לכ-5,130 נקודות, ומדד KOSDAQ עלה כ-+3.7%. [לכתבה](https://example.com/kospi)
- **שבבים וסמסונג:** עסקה בהיקף ${'$'}16.5 מיליארד. [לכתבה](https://example.com/x)

---

### 📊 מניות מעקב · סגירה

> ⚠️ מניית NAIL ירדה מתחת ל-30${'$'} ועומדת על 27.1${'$'}.

| נייר | מחיר | שינוי |
|---|---|---|
| TSLA | 363 | {ירוק}+4.0%{/ירוק} |
| SPCX | 146 | {ירוק}+1.1%{/ירוק} |
| ETH | 1,424 | {אדום}−3.1%{/אדום} |

**בשורה התחתונה:** האינפלציה מתמתנת.

מקורות: [Yahoo Finance](https://finance.yahoo.com/)
""".trimIndent()