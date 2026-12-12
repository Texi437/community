package cn.linli.workorder.matching;

import ai.onnxruntime.OnnxTensor;
import ai.onnxruntime.OrtEnvironment;
import ai.onnxruntime.OrtException;
import ai.onnxruntime.OrtSession;
import cn.linli.common.ApiException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.PreDestroy;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.util.Map;
import java.util.regex.Pattern;

@Component
class BgeEncoder {
    private static final String SINGLE = "\\p{IsHan}\\p{Punct}\\p{P}";
    private static final Pattern TOKEN = Pattern.compile(
        "\\[(?:PAD|UNK|CLS|SEP|MASK)]|[" + SINGLE + "]|[^\\s" + SINGLE + "]+");
    private static final Pattern CONTROL = Pattern.compile("[\\p{C}\uFFFD]");
    private final OrtEnvironment environment = OrtEnvironment.getEnvironment();
    private final OrtSession session;
    private final Map<String, Integer> vocab;

    BgeEncoder(ObjectMapper json) throws IOException, OrtException {
        try (var input = new ClassPathResource("matching/vocab.json").getInputStream()) {
            vocab = json.readValue(input, new TypeReference<>() {});
        }
        try (var input = new ClassPathResource("matching/bge.onnx").getInputStream();
             var options = new OrtSession.SessionOptions()) {
            options.setIntraOpNumThreads(2);
            session = environment.createSession(input.readAllBytes(), options);
        }
    }

    float[] encode(String text) {
        try (var tensor = OnnxTensor.createTensor(environment, new long[][] {tokenize(text)});
             var result = session.run(Map.of("ids", tensor))) {
            return ((float[][]) result.get(0).getValue())[0];
        } catch (OrtException ex) {
            LoggerFactory.getLogger(BgeEncoder.class).error("工单语义编码失败", ex);
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "MATCHING_UNAVAILABLE", "处置建议暂不可用");
        }
    }

    private long[] tokenize(String text) {
        // 单句最长 512 个词元，首尾各留一个位置给模型的边界标记。
        long[] ids = new long[512];
        ids[0] = vocab.get("[CLS]");
        int size = 1;
        var tokens = TOKEN.matcher(CONTROL.matcher(text).replaceAll(""));
        while (size < 511 && tokens.find()) {
            String word = tokens.group();
            Integer id = vocab.get(word);
            if (id != null) {
                ids[size++] = id;
            } else {
                size = appendPieces(word, ids, size);
            }
        }
        ids[size++] = vocab.get("[SEP]");
        return java.util.Arrays.copyOf(ids, size);
    }

    // WordPiece 从最长前缀开始匹配。任一片段无法识别时，整个词记为未知。
    private int appendPieces(String word, long[] ids, int start) {
        int size = start;
        if (word.codePointCount(0, word.length()) <= 100) {
            int offset = 0;
            while (offset < word.length()) {
                int end = word.length();
                Integer id = null;
                while (end > offset) {
                    id = vocab.get((offset == 0 ? "" : "##") + word.substring(offset, end));
                    if (id != null) { break; }
                    end = word.offsetByCodePoints(end, -1);
                }
                if (id == null) { break; }
                if (size < 511) { ids[size++] = id; }
                offset = end;
            }
            if (offset == word.length()) { return size; }
        }
        ids[start] = vocab.get("[UNK]");
        return start + 1;
    }

    @PreDestroy
    void close() throws OrtException {
        session.close();
    }
}
