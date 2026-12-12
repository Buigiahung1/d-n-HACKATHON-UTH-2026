import com.google.zxing.BarcodeFormat;
import com.google.zxing.qrcode.QRCodeWriter;
import java.awt.image.BufferedImage;
import javax.imageio.ImageIO;
import java.io.File;
class MakeQr {
 public static void main(String[] args) throws Exception {
  String content = "https://example.org/qr-check?source=redmi-photo&value=12345";
  var bits = new QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, 800, 800);
  var image = new BufferedImage(800,800,BufferedImage.TYPE_INT_RGB);
  var blank = new BufferedImage(800,800,BufferedImage.TYPE_INT_RGB);
  for(int y=0;y<800;y++) for(int x=0;x<800;x++) {image.setRGB(x,y,bits.get(x,y)?0:0xffffff);blank.setRGB(x,y,0xffffff);}
  ImageIO.write(image,"png",new File("qr-verification/qr-real.png"));
  ImageIO.write(blank,"png",new File("qr-verification/no-qr.png"));
 }
}
