package com.example.neighborhood.ui.home;

import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.ReplacementSpan;
import androidx.core.graphics.PathParser;

/** 有完整字形的标题使用原手写样式。 */
public final class HomeLettering extends ReplacementSpan {
  private final Path strokes;
  private final Paint ink = new Paint(Paint.ANTI_ALIAS_FLAG);

  private HomeLettering(String strokes) {
    this.strokes = PathParser.createPathFromPathData(strokes);
    ink.setStyle(Paint.Style.STROKE);
    ink.setStrokeWidth(4.9f);
    ink.setStrokeCap(Paint.Cap.ROUND);
    ink.setStrokeJoin(Paint.Join.ROUND);
    ink.setShader(new LinearGradient(12, 3, 40, 62, 0xFFFFFFFF, 0xFFE0F2EB, Shader.TileMode.CLAMP));
  }

  public static CharSequence style(String title) {
    // 先检查整句话的字形，避免把手写字和系统字形拼在一起。
    for (int i = 0; i < title.length(); i++) {
      char character = title.charAt(i);
      if (!Character.isWhitespace(character) && strokesFor(character) == null) return title;
    }

    SpannableString text = new SpannableString(title);
    for (int i = 0; i < text.length(); i++) {
      String strokes = strokesFor(text.charAt(i));
      if (strokes != null)
        text.setSpan(new HomeLettering(strokes), i, i + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
    }
    return text;
  }

  @Override public int getSize(Paint paint, CharSequence text, int start, int end, Paint.FontMetricsInt fm) {
    if (fm != null) paint.getFontMetricsInt(fm);
    return Math.round(paint.getTextSize());
  }

  @Override public void draw(Canvas canvas, CharSequence text, int start, int end, float x,
      int top, int baseline, int bottom, Paint paint) {
    float scale = paint.getTextSize() / 66f;
    canvas.save();
    canvas.translate(x + scale * 3, baseline - 54 * scale);
    canvas.scale(scale, scale);
    canvas.skew(-0.045f, 0);
    canvas.drawPath(strokes, ink);
    canvas.restore();
  }

  private static String strokesFor(char character) {
    switch (character) {
      case '说': return "M8,7 L17,15 M5,25 L15,24 L14,51 L23,42 M32,7 L37,15 M53,6 L47,17 M29,20 L56,19 L55,36 L29,37 Z M37,38 Q36,50 25,57 M47,38 L46,53 Q49,58 60,53 L60,46";
      case '遇': return "M7,6 L16,15 M5,25 L15,24 L12,46 Q22,58 60,54 M26,5 L55,5 L54,27 L25,28 Z M26,16 L54,16 M40,6 L39,43 M21,34 L59,33 L58,49 L53,51 M30,43 L49,42 L47,37";
      case '到': return "M4,9 L36,8 M20,10 L7,28 L32,26 L27,18 M5,37 L34,35 M20,28 L19,51 M3,55 L36,48 M43,14 L43,42 M56,5 L55,54 Q54,59 46,54";
      case '的': return "M16,5 L11,16 M6,17 L25,16 L24,53 L5,54 Z M6,33 L24,33 M41,5 Q37,18 31,25 M38,16 L58,15 L56,50 Q55,60 43,53 M37,29 L46,39";
      case '活': return "M8,7 L17,14 M4,23 L14,30 M7,55 L18,39 M29,13 L56,6 M23,25 L61,23 M42,12 L41,36 M28,38 L55,37 L54,56 L27,57 Z";
      case '动': return "M6,12 L31,11 M3,25 L35,24 M19,26 L7,47 L30,44 L25,36 M47,6 L45,31 Q42,49 33,57 M36,22 L59,20 L57,49 Q57,59 47,53";
      case '关': return "M17,6 L24,16 M48,5 L40,18 M9,23 L55,22 M5,37 L59,36 M33,23 Q34,47 7,59 M34,38 Q44,51 59,56";
      case '于': return "M12,10 L53,9 M5,26 L59,25 M35,11 L34,51 Q35,62 23,53";
      case '兴': return "M13,13 L22,29 M29,7 L34,28 M52,9 L44,31 M5,38 L59,37 M24,44 Q17,54 7,59 M40,44 L56,57";
      case '趣': return "M4,18 L28,17 M17,5 L16,31 M3,32 L29,30 M16,32 L15,51 M7,39 L5,55 M17,43 L26,42 M6,47 Q24,60 61,55 M31,9 L49,8 M34,10 L33,44 M45,9 L44,51 M34,22 L44,21 M34,32 L44,31 M28,45 L45,40 M49,22 L61,21 Q60,43 48,51 M50,29 Q54,45 62,49";
      case '信': return "M20,5 Q15,22 5,31 M14,22 L13,57 M40,5 L44,11 M25,17 L61,16 M29,26 L56,25 M29,35 L56,34 M28,44 L56,43 L55,57 L28,58 Z";
      case '息': return "M31,4 L27,11 M17,12 L51,11 L50,39 L16,40 Z M18,21 L49,20 M18,30 L49,29 M9,45 L4,55 M22,44 L21,54 Q29,61 48,55 L49,49 M32,44 L38,51 M54,43 L61,53";
      case '你': return "M22,6 Q16,20 5,30 M15,22 Q14,40 13,56 M38,6 Q34,18 25,25 M33,17 Q45,15 58,16 L53,23 M42,24 Q42,37 41,48 Q41,59 33,52 M30,34 Q27,42 21,46 M50,32 Q56,37 59,43";
      case '好': return "M23,7 Q18,22 10,35 Q22,40 29,48 M6,25 Q16,24 30,21 Q27,42 8,55 M35,13 Q45,11 55,12 Q51,18 44,23 Q50,34 48,47 Q48,60 38,53 M30,32 Q42,30 60,29";
      case '小': return "M32,8 Q33,27 31,47 Q31,58 22,51 M16,27 Q14,37 6,43 M46,25 Q55,31 59,40";
      case '林': return "M5,24 Q15,23 28,21 M19,8 Q18,33 17,55 M17,27 Q12,37 4,44 M20,29 Q25,32 29,37 M31,23 Q43,22 59,19 M45,6 Q44,31 43,55 M43,25 Q37,39 27,48 M46,26 Q51,39 60,45";
      case '社': return "M16,6 Q19,8 22,12 M5,21 Q16,20 25,18 Q23,26 8,39 M17,31 Q16,41 16,55 M21,31 Q26,34 29,38 M32,27 Q44,25 55,24 M44,8 Q43,27 42,50 M28,53 Q42,51 59,50";
      case '区': return "M10,13 Q32,10 54,9 M10,13 Q9,33 9,51 Q29,51 57,48 M21,21 Q34,29 47,41 M47,17 Q39,31 20,43";
      case '新': return "M17,6 L22,10 M6,16 Q20,15 32,14 M11,22 L15,27 M26,20 L22,27 M5,31 Q19,30 31,28 M6,39 Q19,38 29,36 M19,33 Q19,45 17,55 M11,43 Q9,48 5,51 M24,42 L29,47 M55,8 Q48,12 38,14 Q40,36 31,53 M39,28 Q48,26 59,25 M51,27 Q51,40 50,55";
      case '闻': return "M10,7 L15,13 M8,20 Q8,38 7,55 M22,12 Q38,10 56,10 Q56,31 55,49 Q55,58 48,54 M18,21 Q30,20 44,19 M22,22 L21,45 M39,21 L38,50 M23,29 L37,28 M22,36 L37,35 M16,46 Q30,44 45,42";
      case '任': return "M20,7 Q15,21 5,30 M14,23 L13,56 M51,9 Q40,15 28,17 M25,32 L58,29 M42,16 L41,50 M27,53 L56,51";
      case '何': return "M20,6 Q14,23 4,30 M13,22 L12,56 M26,13 L59,10 M53,12 L51,51 Q50,59 42,53 M25,26 L25,44 L39,42 L40,25 Z";
      case '问': return "M10,7 L15,13 M8,21 L7,56 M24,12 L55,10 L54,51 Q53,59 46,54 M22,27 L22,44 L40,42 L41,25 Z";
      case '题': return "M8,9 L8,27 L26,25 L27,8 Z M9,18 L25,16 M4,35 L30,32 M17,34 L16,51 M6,42 Q11,56 32,55 L59,54 M17,42 L27,40 M34,9 L59,7 M46,10 L42,17 M35,19 L35,42 M35,19 L56,17 L55,41 M45,25 L44,36 Q42,45 31,49 M48,43 L58,49";
      case '我': return "M28,8 Q18,13 8,15 M5,27 L58,23 M20,13 L20,48 Q19,58 11,51 M6,43 Q19,37 30,32 M37,6 Q36,36 48,50 Q55,57 59,47 M53,31 Q45,44 29,53 M48,8 L55,14";
      case '们': return "M20,6 Q14,23 4,30 M13,22 L12,55 M31,7 L36,13 M26,22 L25,55 M41,13 L57,12 L56,50 Q55,58 47,53";
      case '都': return "M5,17 L30,15 M18,7 L18,28 M4,30 L33,27 M31,8 Q23,30 4,43 M12,39 L12,55 L28,52 L29,35 L12,39 M13,47 L27,44 M39,12 L56,9 Q54,20 47,28 Q62,44 43,43 M39,12 L38,57";
      case '会': return "M31,6 Q22,24 5,30 M31,6 Q43,20 59,25 M19,28 L45,26 M8,39 L56,36 M28,39 Q24,47 17,53 Q35,52 49,49 M41,43 L53,55";
      case '帮': return "M5,13 L29,11 M6,23 L29,21 M4,33 L29,30 M19,5 Q20,28 7,40 M36,10 L56,8 Q53,17 47,22 Q61,31 42,32 M36,10 L35,36 M12,44 L12,58 M12,44 L52,41 L51,54 Q50,58 45,54 M32,37 L31,60";
      case '助': return "M9,12 L9,49 M9,12 L27,10 L26,46 M10,24 L26,22 M10,36 L26,34 M4,52 L32,45 M33,24 L56,21 Q56,44 51,53 Q48,59 40,52 M43,7 Q44,39 29,56";
      case '您': return "M20,5 Q14,17 5,23 M14,18 L13,35 M36,5 L29,18 M33,12 L56,11 L52,18 M41,18 L40,33 L34,30 M29,24 L24,31 M49,23 L56,29 M11,43 L6,52 M23,40 Q19,57 37,57 Q49,57 50,49 M31,38 L37,44 M52,39 L60,47";

      default: return null;
    }
  }
}
