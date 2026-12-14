(function(){
"use strict";
const $=id=>document.getElementById(id);
const money=n=>"INR "+Number(n||0).toLocaleString("en-IN",{minimumFractionDigits:2,maximumFractionDigits:2});
let selected=null,items=[],currentInvoice=null,searchTimer=null,serviceMasterCache=[];
function alertBox(type,msg){const el=$("opbAlert");el.className="alert "+type;el.textContent=msg;el.style.display="block";}
function clearAlert(){$("opbAlert").style.display="none";}
function patientName(p){return [p.firstName,p.middleName,p.lastName].filter(Boolean).join(" ");}
function selectPatient(p){selected=p;$("opbSelectedPatient").innerHTML="<strong>"+esc(patientName(p))+"</strong><br>MRN: "+esc(p.mrn)+" · "+esc(p.mobile||"");$("opbPatientSearch").value=patientName(p)+" ("+p.mrn+")";$("opbPatientResults").innerHTML="";loadPatientInvoices();}
function esc(s){return String(s??"").replace(/[&<>"']/g,c=>({"&":"&amp;","<":"&lt;",">":"&gt;",'"':"&quot;","'":"&#39;"}[c]));}
async function searchPatients(){
 const q=$("opbPatientSearch").value.trim(),box=$("opbPatientResults");
 if(q.length<2){box.innerHTML="";return;}
 try{const rows=await apiRequest("/patients?q="+encodeURIComponent(q));box.innerHTML=(rows||[]).slice(0,10).map(p=>'<button type="button" class="opb-patient-result" data-patient="'+esc(p.id)+'"><strong>'+esc(patientName(p))+'</strong> · '+esc(p.mrn)+' · '+esc(p.mobile||"")+'</button>').join("")||'<div class="empty">No patients found.</div>';
 box.querySelectorAll("[data-patient]").forEach(b=>b.addEventListener("click",()=>{const p=rows.find(x=>x.id===b.dataset.patient);if(p)selectPatient(p);}));
 }catch(e){box.innerHTML='<div class="empty">'+esc(e.message)+'</div>';}
}
async function loadServiceMaster(){
 try{serviceMasterCache=(await apiRequest("/admin/masters/services")||[]).filter(s=>s.active);}
 catch(e){serviceMasterCache=[];alertBox("error","Unable to load Service Master: "+e.message);}
}
function addItem(description="",qty=1,price=0){
 items.push({serviceId:null,description,quantity:qty,unitPrice:price,gstRate:0});
 renderItems();
}
function renderItems(){
 const options='<option value="">Custom / select service</option>'+serviceMasterCache.map(s=>'<option value="'+esc(s.id)+'">'+esc(s.serviceCode+" - "+s.serviceName)+'</option>').join("");
 $("opbItems").innerHTML=items.map((it,i)=>'<tr><td><select aria-label="Select service" data-i="'+i+'" data-k="serviceId">'+options+'</select><input aria-label="Service description" maxlength="250" value="'+esc(it.description)+'" data-i="'+i+'" data-k="description" placeholder="Description"></td><td><input type="number" min="0.01" step="0.01" value="'+it.quantity+'" data-i="'+i+'" data-k="quantity"></td><td><input type="number" min="0" step="0.01" value="'+it.unitPrice+'" data-i="'+i+'" data-k="unitPrice"></td><td>'+money(Number(it.quantity||0)*Number(it.unitPrice||0)*(1+Number(it.gstRate||0)/100))+'</td><td><button type="button" class="link-btn" data-remove="'+i+'">Remove</button></td></tr>').join("");
 $("opbItems").querySelectorAll("select[data-k=serviceId]").forEach(el=>{const i=Number(el.dataset.i);el.value=items[i].serviceId||"";el.addEventListener("change",()=>{const service=serviceMasterCache.find(s=>String(s.id)===el.value);items[i].serviceId=service?.id||null;items[i].description=service?.serviceName||"";items[i].unitPrice=service?Number(service.defaultRate):0;items[i].gstRate=service?Number(service.gstRate):0;renderItems();});});
 $("opbItems").querySelectorAll("input").forEach(el=>el.addEventListener("input",()=>{const i=Number(el.dataset.i),k=el.dataset.k;items[i][k]=k==="description"?el.value:Number(el.value);updateTotals();}));
 $("opbItems").querySelectorAll("[data-remove]").forEach(el=>el.addEventListener("click",()=>{items.splice(Number(el.dataset.remove),1);renderItems();}));
 updateTotals();
}
function calculate(){
 const gross=items.reduce((s,x)=>{const base=Math.max(0,Number(x.quantity)||0)*Math.max(0,Number(x.unitPrice)||0);return s+base+base*Math.max(0,Number(x.gstRate)||0)/100;},0);
 const val=Math.max(0,Number($("opbDiscountValue").value)||0);
 const discount=$("opbDiscountType").value==="PERCENT"?gross*Math.min(100,val)/100:Math.min(gross,val);
 return {gross,discount,net:Math.max(0,gross-discount)};
}
function updateTotals(){
 const t=calculate();$("opbGross").textContent=money(t.gross);$("opbDiscount").textContent=money(t.discount);$("opbNet").textContent=money(t.net);$("opbPayable").textContent=money(t.net);
}
async function saveInvoice(){
 clearAlert();
 if(!selected){alertBox("error","Select a patient first.");return;}
 if(!items.length||items.some(x=>!x.description.trim()||!(Number(x.quantity)>0)||Number(x.unitPrice)<0)){alertBox("error","Enter a valid description, quantity and rate for every line item.");return;}
 const payload={patientId:selected.id,payorName:$("opbPayor").value.trim()||null,remarks:$("opbRemarks").value.trim()||null,discountType:$("opbDiscountType").value,discountValue:Number($("opbDiscountValue").value||0),discountReason:$("opbDiscountReason").value.trim()||null,authorizedBy:$("opbAuthorizedBy").value.trim()||null,items:items.map(x=>({serviceId:x.serviceId||null,description:x.description.trim(),quantity:Number(x.quantity),unitPrice:Number(x.unitPrice)}))};
 const btn=$("opbSave");btn.disabled=true;btn.textContent="Saving...";
 try{currentInvoice=await apiRequest("/op-billing/invoices",{method:"POST",body:JSON.stringify(payload)});alertBox("success","Draft invoice "+currentInvoice.invoice_number+" saved to PostgreSQL.");renderCurrentInvoice();await loadPatientInvoices();}
 catch(e){alertBox("error",e.message||"Unable to save invoice.");}
 finally{btn.disabled=false;btn.textContent="Save Draft";}
}
async function approveInvoice(){
 if(!currentInvoice||currentInvoice.status!=="Draft")return;
 if(!confirm("Approve invoice "+currentInvoice.invoice_number+"?"))return;
 try{currentInvoice=await apiRequest("/op-billing/invoices/"+currentInvoice.id+"/approve",{method:"POST"});alertBox("success","Invoice approved.");renderCurrentInvoice();await loadPatientInvoices();}
 catch(e){alertBox("error",e.message);}
}
async function recordPayment(){
 if(!currentInvoice||currentInvoice.status!=="Approved"){alertBox("error","Approve the invoice before recording payment.");return;}
 const amount=Number($("opbPaymentAmount").value),mode=$("opbPaymentMode").value;
 if(!(amount>0)){alertBox("error","Enter a valid payment amount.");return;}
 try{currentInvoice=await apiRequest("/op-billing/invoices/"+currentInvoice.id+"/payments",{method:"POST",body:JSON.stringify({paymentMode:mode,amount,referenceNumber:$("opbPaymentRef").value.trim()||null})});$("opbPaymentAmount").value="";$("opbPaymentRef").value="";alertBox("success","Payment recorded.");renderCurrentInvoice();await loadPatientInvoices();}
 catch(e){alertBox("error",e.message);}
}
function renderCurrentInvoice(){
 const inv=currentInvoice;if(!inv)return;
 $("opbCurrentInvoice").classList.remove("hidden");
 $("opbInvoiceMeta").textContent=inv.invoice_number+" · "+new Date(inv.invoice_date).toLocaleString();
 $("opbInvoiceStatus").textContent=inv.status;$("opbInvoiceStatus").className="opb-status "+inv.status.toLowerCase();
 $("opbPaymentCollected").textContent=money(inv.collected_amount);$("opbPaymentBalance").textContent=money(Number(inv.net_amount)-Number(inv.collected_amount));
 $("opbApprove").disabled=inv.status!=="Draft";
 $("opbPaymentPanel").classList.toggle("hidden",inv.status!=="Approved");
 $("opbSavedLines").innerHTML=(inv.items||[]).map(x=>'<tr><td>'+esc(x.description)+'</td><td>'+x.quantity+'</td><td>'+money(x.unit_price)+'</td><td>'+money(x.line_amount)+'</td></tr>').join("");
}
async function loadPatientInvoices(){
 if(!selected)return;
 try{const rows=await apiRequest("/op-billing/invoices?patientId="+encodeURIComponent(selected.id));$("opbPreviousRows").innerHTML=(rows||[]).map(x=>'<tr><td>'+esc(x.invoice_number)+'</td><td>'+new Date(x.invoice_date).toLocaleDateString()+'</td><td><span class="opb-status '+String(x.status).toLowerCase()+'">'+esc(x.status)+'</span></td><td>'+money(x.net_amount)+'</td><td>'+money(x.collected_amount)+'</td><td><button type="button" class="link-btn" data-open-invoice="'+x.id+'">View</button></td></tr>').join("");$("opbPreviousEmpty").classList.toggle("hidden",(rows||[]).length>0);$("opbPreviousRows").querySelectorAll("[data-open-invoice]").forEach(b=>b.addEventListener("click",async()=>{try{currentInvoice=await apiRequest("/op-billing/invoices/"+b.dataset.openInvoice);renderCurrentInvoice();}catch(e){alertBox("error",e.message);}}));}
 catch(e){$("opbPreviousRows").innerHTML='<tr><td colspan="6">'+esc(e.message)+'</td></tr>';}
}
function newInvoice(){
 if(searchTimer){clearTimeout(searchTimer);searchTimer=null;}
 selected=null;
 currentInvoice=null;
 items=[];
 $("opbPatientSearch").value="";
 $("opbPatientResults").innerHTML="";
 $("opbSelectedPatient").textContent="No patient selected";
 $("opbItems").innerHTML="";
 $("opbPayor").value="";
 $("opbRemarks").value="";
 $("opbDiscountType").value="PERCENT";
 $("opbDiscountValue").value="0";
 $("opbDiscountReason").value="";
 $("opbAuthorizedBy").value=window.medaxisCurrentUser?.fullName||"";
 $("opbPaymentMode").selectedIndex=0;
 $("opbPaymentAmount").value="";
 $("opbPaymentRef").value="";
 $("opbPreviousRows").innerHTML="";
 $("opbPreviousEmpty").classList.remove("hidden");
 $("opbCurrentInvoice").classList.add("hidden");
 $("opbSavedLines").innerHTML="";
 $("opbPaymentCollected").textContent=money(0);
 $("opbPaymentBalance").textContent=money(0);
 $("opbApprove").disabled=true;
 $("opbPaymentPanel").classList.add("hidden");
 updateTotals();
 clearAlert();
}
function exportInvoice(){
 if(!currentInvoice)return;
 const inv=currentInvoice,p=selected||{firstName:inv.first_name,lastName:inv.last_name,mrn:inv.mrn};
 if(!window.jspdf?.jsPDF){window.print();return;}
 const doc=new window.jspdf.jsPDF();doc.setFontSize(18);doc.text("MedAxis - OP Billing Invoice",14,18);doc.setFontSize(10);
 doc.text("Invoice: "+inv.invoice_number,14,28);doc.text("Date: "+new Date(inv.invoice_date).toLocaleString(),14,34);doc.text("Patient: "+patientName(p),14,42);doc.text("MRN: "+(p.mrn||""),14,48);
 let y=60;doc.text("Description",14,y);doc.text("Qty",120,y);doc.text("Rate",145,y);doc.text("Amount",175,y,{align:"right"});y+=7;
 (inv.items||[]).forEach(x=>{doc.text(String(x.description).slice(0,55),14,y);doc.text(String(x.quantity),120,y);doc.text(money(x.unit_price),145,y);doc.text(money(x.line_amount),175,y,{align:"right"});y+=7;if(y>265){doc.addPage();y=20;}});
 y+=8;doc.text("Gross: "+money(inv.gross_amount),140,y);y+=7;doc.text("Discount: "+money(inv.discount_amount),140,y);y+=7;doc.setFontSize(12);doc.text("Net Amount: "+money(inv.net_amount),140,y);y+=9;doc.setFontSize(10);doc.text("Collected: "+money(inv.collected_amount),140,y);y+=7;doc.text("Balance: "+money(Number(inv.net_amount)-Number(inv.collected_amount)),140,y);
 if(inv.remarks){y+=12;doc.text("Remarks: "+String(inv.remarks).slice(0,150),14,y);}
 doc.save(inv.invoice_number+".pdf");
}
function init(){
 $("opbPatientSearch").addEventListener("input",()=>{clearTimeout(searchTimer);searchTimer=setTimeout(searchPatients,250);});
 $("opbAddItem").addEventListener("click",()=>addItem());
 $("opbDiscountType").addEventListener("change",updateTotals);$("opbDiscountValue").addEventListener("input",updateTotals);
 $("opbSave").addEventListener("click",saveInvoice);$("opbApprove").addEventListener("click",approveInvoice);$("opbAddPayment").addEventListener("click",recordPayment);
 $("opbNew").addEventListener("click",newInvoice);$("opbExport").addEventListener("click",exportInvoice);
}
document.addEventListener("DOMContentLoaded",init);
window.loadOpBilling=async()=>{await loadServiceMaster();newInvoice();};
})();