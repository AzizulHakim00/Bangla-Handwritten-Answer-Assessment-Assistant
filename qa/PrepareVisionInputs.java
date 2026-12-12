import java.awt.*;
import java.awt.image.BufferedImage;
import java.nio.file.*;
import javax.imageio.ImageIO;

/** Same image preparation as AiAssessment.imageUrl; no credentials or provider calls. */
class PrepareVisionInputs {
    public static void main(String[] args) throws Exception {
        Path output=Path.of("qa/runtime/vision-images");Files.createDirectories(output);
        int count=0;
        try(var paths=Files.list(Path.of("qa/runtime/handwriting"))) {
            for(Path input:paths.filter(p->p.toString().endsWith(".jpg")).toList()) {
                BufferedImage image=ImageIO.read(input.toFile());
                double scale=Math.min(1,1600.0/Math.max(image.getWidth(),image.getHeight()));
                var sized=new BufferedImage(Math.max(1,(int)(image.getWidth()*scale)),Math.max(1,(int)(image.getHeight()*scale)),BufferedImage.TYPE_INT_RGB);
                Graphics2D graphics=sized.createGraphics();
                graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_BICUBIC);
                graphics.drawImage(image,0,0,sized.getWidth(),sized.getHeight(),Color.WHITE,null);graphics.dispose();
                ImageIO.write(sized,"jpg",output.resolve(input.getFileName()).toFile());count++;
            }
        }
        System.out.println("Prepared "+count+" images using the existing 1600px bicubic/JPEG policy");
    }
}
