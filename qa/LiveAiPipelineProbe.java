package com.assessment.controller;

import com.assessment.service.DocumentService;
import com.assessment.service.GroqClient;
import tools.jackson.databind.ObjectMapper;
import java.awt.image.BufferedImage;
import java.io.*;
import java.math.BigDecimal;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.zip.ZipFile;
import javax.imageio.ImageIO;

/** Explicit manual synthetic integration probe, not an automatically enabled CI test. */
public class LiveAiPipelineProbe {
    public static void main(String[] args) throws Exception {
        String key=new BufferedReader(new InputStreamReader(System.in)).readLine();
        if(key==null||!key.startsWith("gsk_"))throw new IllegalArgumentException("Supply the provider key on private stdin");
        var report=new LinkedHashMap<String,Object>();
        boolean textOnly=args.length>2&&"--verified-text-only".equals(args[2]);
        report.put("scope",textOnly?"Production GroqClient.text and AiAssessment.suggest on manually verified synthetic input; no vision request in this check":"Production GroqClient and AiAssessment readRegions/suggest; synthetic image and verified synthetic text only");
        report.put("maximum_generation_requests",textOnly?1:3);
        report.put("credential","Private stdin/process memory only; never recorded");
        var json=new ObjectMapper();
        try {
            Path image=Path.of(args[0]);
            var client=new GroqClient(true,key,"","qwen/qwen3.8-27b","openai/gpt-oss-20b");
            key=null;
            var documents=new DocumentService("qa/runtime/live-component-storage") {
                @Override public BufferedImage page(Map<String,Object> script,int page)throws IOException {
                    if(page!=1)throw new IOException("Synthetic fixture has only one page");
                    return ImageIO.read(image.toFile());
                }
            };
            var ai=new AiAssessment(client,documents);
            String digest=HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(image)));
            var script=Map.<String,Object>of("id","SCR-live-provider","tenant","_assessment_demo","sha256",digest);
            Map<String,Object> extraction;
            if(textOnly) {
                try(var zip=new ZipFile(args[1])) {
                    var ground=json.readTree(zip.getInputStream(zip.getEntry("ground_truth.json")).readAllBytes());
                    String verified=ground.at("/students/0/answers/0/text").asText();
                    extraction=Map.of("candidate",verified,"uncertain",false,"status","MANUALLY_VERIFIED_SYNTHETIC",
                        "sourceSpans",List.of(Map.of("start",0,"end",verified.length(),"source",Map.of("page",1,"x",0,"y",0,"width",1,"height",1))));
                }
            } else extraction=ai.readRegions(script,List.of(Map.of("page",1,"x",0,"y",0,"width",1,"height",1)),digest);
            String candidate=Objects.toString(extraction.get("candidate"),"");
            if(candidate.isBlank()||((List<?>)extraction.get("sourceSpans")).isEmpty())throw new IllegalStateException("No source-linked synthetic reading");
            report.put("vision_state",extraction.get("status"));
            report.put("source_spans",((List<?>)extraction.get("sourceSpans")).size());
            report.put("uncertain",extraction.get("uncertain"));
            report.put("candidate_characters",candidate.length());
            report.put("source_sha256",digest);
            try(var zip=new ZipFile(args[1])) {
                var ground=json.readTree(zip.getInputStream(zip.getEntry("ground_truth.json")).readAllBytes());
                String verified=ground.at("/students/0/answers/0/text").asText();
                var answer=new LinkedHashMap<String,Object>(Map.of("id","ANS-live-provider","question",1,
                    "description",ground.at("/questions/0/prompt").asText(),"rubricVersion","RUB-live-provider",
                    "ocr",verified,"criteria",List.of(Map.of("text",ground.at("/questions/0/key").asText(),"marks",10))));
                if(!textOnly)Thread.sleep(10000);
                var suggestion=ai.suggest(answer,extraction,false);
                int supported=0;
                for(var value:(List<?>)suggestion.get("criteria")) {
                    var row=(Map<?,?>)value;
                    if(row.containsKey("score")) {
                        BigDecimal score=new BigDecimal(row.get("score").toString());
                        String quote=row.get("evidence").toString();
                        if(score.signum()<0||score.compareTo(BigDecimal.TEN)>0||!verified.contains(quote)||!candidate.contains(quote)||!(row.get("source")instanceof Map))throw new IllegalStateException("Unbounded or unsupported suggestion");
                        supported++;
                    }
                }
                if(answer.containsKey("score"))throw new IllegalStateException("Provider changed a final human mark");
                report.put("suggestion_state",suggestion.get("status"));
                report.put("supported_advisory_criteria",supported);
                report.put("positive_suggestions_require_exact_quote_and_source",true);
                report.put("final_human_mark_mutated",false);
                report.put("human_verified_synthetic_text_supplied",true);
            }
            report.put("status","PASS");
        } catch(Exception error) {
            report.put("status","FAIL");report.put("error_type",error.getClass().getSimpleName());
            if(error instanceof GroqClient.Unavailable unavailable)report.put("retry_seconds",unavailable.retrySeconds());
        }
        Files.writeString(Path.of("qa/evidence/live-ai-pipeline.json"),json.writerWithDefaultPrettyPrinter().writeValueAsString(report));
        System.out.println(json.writeValueAsString(report));
        if(!"PASS".equals(report.get("status")))System.exit(1);
    }
}
