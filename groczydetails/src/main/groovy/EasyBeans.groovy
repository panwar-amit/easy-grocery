import com.github.panwaramit.easy.groczy.details.*
import com.github.panwaramit.easy.groczy.details.web.*

logger.info "[${extension.id}] registering beans"

easyCoreBeans {
    groczyProductDetails(ProductDetails)
    groczyProductDetailsController(ProductDetailsController)
}

logger.info "[${extension.id}] beans registered"
